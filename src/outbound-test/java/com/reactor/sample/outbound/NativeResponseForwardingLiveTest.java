package com.reactor.sample.outbound;

import java.io.IOException;
import java.net.ServerSocket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Remote-only, matching JNI artifact required; never enabled by the normal unit suite. */
@EnabledIfSystemProperty(named = "reactor.test.outbound-native-response", matches = "true")
class NativeResponseForwardingLiveTest {
    @TempDir Path directory;

    @Test
    void explicitNativeForwardingPreservesBodiesStatusAndHeadersAlongsideTheDecoder() throws Exception {
        int backendPort = port();
        Path backendLog = directory.resolve("backend.log");
        Process backend = start(backendLog, backendPort, "-Dsample.backend.enabled=true",
                "-Dsample.api.enabled=false", "-Dsample.outbound.enabled=false",
                "-Dsample.outbound.native-response.enabled=false");
        Process app = null;
        try (var http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()) {
            ready(http, backend, backendLog, backendPort, "/stock/small");
            int appPort = port();
            Path legacyLog = directory.resolve("decoder-only.log");
            app = start(legacyLog, appPort, "-Dsample.stock.base-url=http://127.0.0.1:" + backendPort,
                    "-Dsample.outbound.native-response.enabled=false");
            ready(http, app, legacyLog, appPort, "/api/v1/account/health");
            assertEquals(404, get(http, appPort, "/api/v1/stock/native/small").statusCode());
            assertArrayEquals(get(http, backendPort, "/stock/small").body(),
                    get(http, appPort, "/api/v1/stock/small").body());
            stop(app);
            app = null;

            appPort = port();
            Path nativeLog = directory.resolve("native-forwarding.log");
            app = start(nativeLog, appPort, "-Dsample.stock.base-url=http://127.0.0.1:" + backendPort,
                    "-Dsample.outbound.native-response.enabled=true");
            ready(http, app, nativeLog, appPort, "/api/v1/account/health");
            for (String kind : List.of("small", "large", "binary", "error")) {
                var expected = get(http, backendPort, "/stock/" + kind);
                assertEquals(kind.equals("error") ? 500 : 200, expected.statusCode(), "upstream " + kind);
                if (kind.equals("large")) assertTrue(expected.body().length > 64 * 1024);
                for (int attempt = 0; attempt < 4; attempt++) {
                    var actual = get(http, appPort, "/api/v1/stock/native/" + kind);
                    assertEquals(kind.equals("error") ? 500 : 200, actual.statusCode(), kind);
                    assertArrayEquals(expected.body(), actual.body(), kind);
                    assertEquals(expected.headers().allValues("content-type"),
                            actual.headers().allValues("content-type"), kind);
                    assertEquals(expected.headers().allValues("x-sample-body"),
                            actual.headers().allValues("x-sample-body"), kind);
                }
                // Both consumers stay live and use the one injected outbound runtime.
                var legacy = get(http, appPort, "/api/v1/stock/small");
                assertEquals(200, legacy.statusCode());
                assertArrayEquals(get(http, backendPort, "/stock/small").body(), legacy.body());
            }
        } finally {
            try {
                stop(app);
            } finally {
                stop(backend);
            }
        }
    }

    private Process start(Path log, int port, String... extra) throws IOException {
        String library = System.getProperty("rust.lib.path");
        assertNotNull(library, "Set rust.lib.path to the matching full JNI artifact");
        assertTrue(Files.isRegularFile(Path.of(library)), library);
        String classpath = System.getProperty("reactor.test.child-classpath",
                System.getProperty("surefire.test.class.path", System.getProperty("java.class.path")));
        var args = new ArrayList<>(List.of(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-Xms8m", "-Xmx32m", "-Xss256k", "-XX:ActiveProcessorCount=1",
                "-Dserver.host=127.0.0.1", "-Dserver.port=" + port, "-Drust.lib.path=" + library,
                "-Dreactor.security.enabled=true", "-Dsample.edge.jwt.enabled=false",
                "-Dreactor.security.jwt.hmac-secret=test-only-012345678901234567890123456789",
                "-Dsample.backend.enabled=false", "-Dsample.api.enabled=true",
                "-Dsample.outbound.enabled=true", "-Dsample.outbound.breaker.enabled=false",
                "-Dreactor.http-client.transport=rust-native", "-Dreactor.http-client.native.tls.enabled=true",
                "-Dreactor.http-client.max-response-bytes=262144"));
        args.addAll(List.of(extra));
        args.addAll(List.of("-cp", classpath, OutboundApplication.class.getName()));
        return new ProcessBuilder(args).redirectErrorStream(true).redirectOutput(log.toFile()).start();
    }

    private static void ready(HttpClient http, Process process, Path log, int port, String path)
            throws Exception {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(45);
        while (process.isAlive() && System.nanoTime() < deadline) {
            try {
                if (get(http, port, path).statusCode() == 200) return;
            } catch (IOException notReady) {
                // The child has not bound its loopback listener yet.
            }
            process.waitFor(100, TimeUnit.MILLISECONDS);
        }
        fail("Sample did not become ready: " + Files.readString(log));
    }

    private static HttpResponse<byte[]> get(HttpClient http, int port, String path) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .timeout(Duration.ofSeconds(5)).GET().build();
        return http.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static int port() throws IOException {
        try (var socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    private static void stop(Process process) throws InterruptedException {
        if (process == null) return;
        process.destroy();
        if (!process.waitFor(5, TimeUnit.SECONDS)) {
            process.destroyForcibly();
            assertTrue(process.waitFor(5, TimeUnit.SECONDS), "Child process did not stop");
        }
    }
}
