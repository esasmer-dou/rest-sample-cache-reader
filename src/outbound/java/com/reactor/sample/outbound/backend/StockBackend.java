package com.reactor.sample.outbound.backend;

import com.reactor.rust.annotations.GetMapping;
import com.reactor.rust.annotations.NativeStaticRoute;
import com.reactor.rust.annotations.RestController;
import com.reactor.rust.annotations.RequiresProperty;
import com.reactor.rust.http.RawResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Deterministic standalone upstream fixture. No external database or Redis. */
@RestController("/stock")
@RequiresProperty(name = "sample.backend.enabled", value = "true")
public final class StockBackend {
    private final RawResponse small = RawResponse.registeredJson("{\"stock\":42}".getBytes(StandardCharsets.UTF_8));
    private final RawResponse heavy = RawResponse.registeredJson(("{\"description\":\"" + "inventory-".repeat(400) + "\",\"stock\":42}").getBytes(StandardCharsets.UTF_8));
    private final RawResponse large = RawResponse.registeredJson(("{\"description\":\"" + "x".repeat(128 * 1024) + "\",\"stock\":42}").getBytes(StandardCharsets.UTF_8));
    private final RawResponse binary = RawResponse.registered(
            new byte[] {0, 1, 2, 0x7f, (byte) 0x80, (byte) 0xff, 0, 10, 13, 34, 92},
            Map.of("Content-Type", "application/octet-stream", "X-Sample-Body", "binary"), 200);
    private final RawResponse error = RawResponse.registered("{\"error\":\"upstream_unavailable\"}".getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json; charset=utf-8"), 500);
    @NativeStaticRoute @GetMapping("/small") public RawResponse small() { return small; }
    @NativeStaticRoute @GetMapping("/heavy") public RawResponse heavy() { return heavy; }
    @NativeStaticRoute @GetMapping("/large") public RawResponse large() { return large; }
    @NativeStaticRoute @GetMapping("/binary") public RawResponse binary() { return binary; }
    @NativeStaticRoute @GetMapping("/error") public RawResponse error() { return error; }
}
