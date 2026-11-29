package com.reactor.sample.outbound;

import com.reactor.rust.annotations.GetMapping;
import com.reactor.rust.annotations.RequiresProperty;
import com.reactor.rust.http.RawResponse;
import com.reactor.rust.http.client.ReactorHttpClientRuntime;
import java.lang.reflect.ParameterizedType;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.CompletionStage;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.api.parallel.Resources;
import static org.junit.jupiter.api.Assertions.*;

/** Contract/compilation checks: no native library, socket or application startup. */
@ResourceLock(Resources.SYSTEM_PROPERTIES)
class NativeStockHandlerContractTest {
    private final Map<String, String> previous = new HashMap<>();

    @BeforeEach
    void configure() {
        property(NativeStockHandler.ENABLED_PROPERTY, "false");
        property("sample.outbound.enabled", "true");
        property("reactor.http-client.transport", "rust-native");
        property("reactor.http-client.native.tls.enabled", "true");
        property("reactor.http-client.max-response-bytes", "262144");
    }

    @AfterEach
    void restore() {
        previous.forEach((key, value) -> {
            if (value == null) System.clearProperty(key);
            else System.setProperty(key, value);
        });
    }

    @Test
    void nativeForwardingDefaultsOffAndIsConditionallyRegistered() throws Exception {
        var defaults = new Properties();
        try (var resource = OutboundApplication.class.getResourceAsStream("/rust-spring.properties")) {
            assertNotNull(resource, "Compile/run this suite with the outbound profile resources");
            defaults.load(resource);
        }
        assertEquals("false", defaults.getProperty(NativeStockHandler.ENABLED_PROPERTY));
        var condition = Arrays.stream(NativeStockHandler.class.getAnnotationsByType(RequiresProperty.class))
                .filter(value -> value.name().equals(NativeStockHandler.ENABLED_PROPERTY))
                .findFirst().orElseThrow();
        assertEquals("true", condition.value());
        assertFalse(condition.matchIfMissing());
        assertTrue(Arrays.stream(StockHandler.class.getAnnotationsByType(RequiresProperty.class))
                .noneMatch(value -> value.name().equals(NativeStockHandler.ENABLED_PROPERTY)));
    }

    @Test
    void preparedNativeRoutesUseOneInjectedRuntimeAndReturnOwnedResponses() throws Exception {
        var constructors = NativeStockHandler.class.getConstructors();
        assertEquals(1, constructors.length);
        assertArrayEquals(new Class<?>[] {ReactorHttpClientRuntime.class}, constructors[0].getParameterTypes());
        assertEquals(4, Arrays.stream(NativeStockHandler.class.getDeclaredFields())
                .filter(field -> field.getType() == ReactorHttpClientRuntime.PreparedRequest.class).count());
        for (String route : List.of("small", "large", "binary", "error")) {
            var method = NativeStockHandler.class.getMethod(route);
            assertEquals("/" + route, method.getAnnotation(GetMapping.class).value());
            assertEquals(CompletionStage.class, method.getReturnType());
            assertArrayEquals(new Class<?>[] {RawResponse.class},
                    ((ParameterizedType) method.getGenericReturnType()).getActualTypeArguments());
        }
        try (var resource = NativeStockHandler.class.getResourceAsStream("NativeStockHandler.class")) {
            assertNotNull(resource);
            String symbols = new String(resource.readAllBytes(), StandardCharsets.ISO_8859_1);
            assertTrue(symbols.contains("executeNativeResponse"));
            assertFalse(symbols.contains("fromProperties"), "The handler must not create another runtime");
            assertFalse(symbols.contains("getBody"), "Do not materialize the native payload in Java");
        }
        assertEquals(byte[].class, ((ParameterizedType) StockClient.class.getMethod("small")
                .getGenericReturnType()).getActualTypeArguments()[0]);
        assertEquals(byte[].class, ((ParameterizedType) ProtectedStockClient.class.getMethod("heavy")
                .getGenericReturnType()).getActualTypeArguments()[0]);
    }

    @Test
    void disabledNativeForwardingDoesNotConstrainTheLegacyDecoderTransport() {
        property("reactor.http-client.transport", "jdk");
        property("reactor.http-client.max-response-bytes", "8192");
        property("reactor.http-client.native.tls.enabled", "false");
        assertDoesNotThrow(NativeStockHandler::validateConfiguration);
    }

    @Test
    void explicitOptInRequiresNativeTransportAndTheLargeResponseLimit() {
        property(NativeStockHandler.ENABLED_PROPERTY, "true");
        assertDoesNotThrow(NativeStockHandler::validateConfiguration);
        property("reactor.http-client.transport", "jdk");
        assertThrows(IllegalStateException.class, NativeStockHandler::validateConfiguration);
        property("reactor.http-client.transport", "native");
        assertDoesNotThrow(NativeStockHandler::validateConfiguration);
        property("reactor.http-client.native.tls.enabled", "false");
        assertThrows(IllegalStateException.class, NativeStockHandler::validateConfiguration);
        property("reactor.http-client.native.tls.enabled", "true");
        property("sample.outbound.enabled", "false");
        assertThrows(IllegalStateException.class, NativeStockHandler::validateConfiguration);
        property("sample.outbound.enabled", "true");
        property("reactor.http-client.max-response-bytes", "8192");
        assertThrows(IllegalStateException.class, NativeStockHandler::validateConfiguration);
    }

    private void property(String key, String value) {
        if (!previous.containsKey(key)) previous.put(key, System.getProperty(key));
        System.setProperty(key, value);
    }
}
