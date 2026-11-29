package com.reactor.sample.outbound;

import com.reactor.rust.annotations.GetMapping;
import com.reactor.rust.annotations.RequiresProperty;
import com.reactor.rust.annotations.RestController;
import com.reactor.rust.annotations.RouteWorkload;
import com.reactor.rust.config.PropertiesLoader;
import com.reactor.rust.http.RawResponse;
import com.reactor.rust.http.client.ReactorHttpClientRuntime;
import java.util.concurrent.CompletionStage;

/** Opt-in body forwarding; the REST completion path takes ownership of each response. */
@RestController("/api/v1/stock/native")
@RouteWorkload(value = RouteWorkload.Type.RPC_READ, budget = "stock")
@RequiresProperty(name = "sample.outbound.native-response.enabled", value = "true")
@RequiresProperty(name = "sample.outbound.enabled", value = "true", matchIfMissing = true)
public final class NativeStockHandler {
    static final String ENABLED_PROPERTY = "sample.outbound.native-response.enabled";
    private final ReactorHttpClientRuntime.PreparedRequest small;
    private final ReactorHttpClientRuntime.PreparedRequest large;
    private final ReactorHttpClientRuntime.PreparedRequest binary;
    private final ReactorHttpClientRuntime.PreparedRequest error;

    public NativeStockHandler(ReactorHttpClientRuntime runtime) {
        // The generated decoder clients use this same bootstrap-managed runtime.
        var client = runtime.client("sample.stock.base-url");
        small = client.prepare("GET", "/stock/small", null, "application/json", 2000, 0, true);
        large = client.prepare("GET", "/stock/large", null, "application/json", 2000, 0, true);
        binary = client.prepare("GET", "/stock/binary", null, "application/octet-stream", 2000, 0, true);
        error = client.prepare("GET", "/stock/error", null, "application/json", 2000, 0, true);
    }

    static void validateConfiguration() {
        if (!PropertiesLoader.getBoolean(ENABLED_PROPERTY, false)) return;
        String transport = PropertiesLoader.get("reactor.http-client.transport", "jdk");
        if (!PropertiesLoader.getBoolean("sample.outbound.enabled", true)
                || !("rust-native".equals(transport) || "native".equals(transport))
                || !PropertiesLoader.getBoolean("reactor.http-client.native.tls.enabled", true)) {
            throw new IllegalStateException(ENABLED_PROPERTY
                    + " requires sample.outbound.enabled=true, reactor.http-client.transport=rust-native"
                    + " and reactor.http-client.native.tls.enabled=true; no decoder fallback");
        }
        if (PropertiesLoader.getInt("reactor.http-client.max-response-bytes", 8 * 1024 * 1024) < 262_144) {
            throw new IllegalStateException(ENABLED_PROPERTY
                    + " requires reactor.http-client.max-response-bytes>=262144 for the large fixture");
        }
    }

    @GetMapping("/small")
    public CompletionStage<RawResponse> small() {
        return small.request().executeNativeResponse();
    }

    @GetMapping("/large")
    public CompletionStage<RawResponse> large() {
        return large.request().executeNativeResponse();
    }

    @GetMapping("/binary")
    public CompletionStage<RawResponse> binary() {
        return binary.request().executeNativeResponse();
    }

    @GetMapping("/error")
    public CompletionStage<RawResponse> error() {
        return error.request().executeNativeResponse();
    }
}
