# Call A Stock Service And Protect Account APIs

[English](OUTBOUND.md) | [Turkish](OUTBOUND.tr.md)

Build this optional sample profile from the source checkout; its application is
not in the default published `0.8.0` reader JAR. It uses generated HTTP clients,
a circuit breaker and a native HS256 filter. The published `4.9.0` native package
already includes `outbound-http` and `edge-jwt`; no native rebuild is needed just
to include those features. The normal Redis reader is unchanged. Do not combine
the `outbound`, `native-view` and default application builds.

## What Runs Where?

| Operation | Owner |
| --- | --- |
| Stock business method and response choice | Java |
| Generated client and per-method circuit decision | Java, without a dynamic proxy |
| Outbound HTTP/1 sockets and connection reuse | Separate Rust Tokio runtime |
| Completion, decoding and application continuations | Bounded Java completion worker |
| Optional rejection of invalid HS256 tokens | Rust, before the JNI queue |
| Valid identity, roles and business authorization | Existing Java security starter |

There is no Redis or database call in this build. The current matching native
transport supports HTTP/1 over HTTP or verified HTTPS. Use the JDK decoder path
for proxies or HTTP/2. Native response forwarding below requires native transport;
it never falls back to the JDK decoder.

## Build With Matching Dependencies

Resolve the matching published `4.9.0` core, platform and starters with Maven,
then build this sample profile. Use their matching native library, which already
contains `outbound-http,edge-jwt`. A custom native build is only needed if you
deliberately select an artifact without the required features.
See [native HTTP build requirements](https://github.com/esasmer-dou/rust-java-rest/blob/master/platform/starter-http-client/NATIVE-INTEGRATION.md).

```sh
mvn -Poutbound -DskipTests package
```

The result goes to `target-outbound`, not the default Redis reader's `target`.
The compiler generates the clients and startup index; no runtime scanning or
reflection is needed for this example.

## Run The Local Upstream

Open one terminal in this repository. The following Linux example uses an
absolute library path. Replace it with the matching DLL path on Windows.

```sh
SAMPLE_API_ENABLED=false SAMPLE_OUTBOUND_ENABLED=false \
SAMPLE_BACKEND_ENABLED=true REACTOR_SECURITY_ENABLED=false SERVER_PORT=8082 \
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

The same entry point starts only `StockBackend`. Unused client factories are not
created. The backend exposes small/large JSON, binary bytes and a deliberate HTTP 500.

## Run The REST Application

Use a separate terminal. This secret is **only for this local example**. Supply a
high-entropy secret from your deployment's Secret in real environments.

```sh
export REACTOR_SECURITY_JWT_HMAC_SECRET='test-only-012345678901234567890123456789'
export SAMPLE_STOCK_BASE_URL=http://127.0.0.1:8082
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

```sh
curl -i http://127.0.0.1:8080/api/v1/account/health
curl -i http://127.0.0.1:8080/api/v1/stock/small
curl -i http://127.0.0.1:8080/api/v1/stock/heavy
curl -i http://127.0.0.1:8080/api/v1/stock/error
curl -i http://127.0.0.1:8080/api/v1/stock/error
```

The first error call reaches the upstream and returns an error. An immediate
second call is rejected with 503 while that method's circuit is open. Small/heavy
methods have independent breakers. The example's short recovery interval makes
this visible; choose a recovery interval suitable for your real dependency.

These existing decoder routes return `CompletionStage<RawResponse>`. The JNI
worker does not wait on the socket. Their responses still become Java `byte[]`
and `RawResponse`; enabling the separate forwarding routes does not change them.

## Opt In To Native Body Forwarding

K-001: JNI. Build against the current matching core, HTTP starter and full native
artifact from the same source revision, including native response completion.
Having `outbound-http` alone in an older binary is not sufficient. The narrow
REST+Redis candidate does not support this sample. No new feature combination or
FFM path is needed.

`sample.outbound.native-response.enabled` defaults to `false`; the forwarding
routes do not exist unless explicitly enabled in this `outbound` profile. Keep
the upstream and base URL above, then restart the application with:

```sh
SAMPLE_OUTBOUND_NATIVE_RESPONSE_ENABLED=true \
REACTOR_HTTP_CLIENT_TRANSPORT=rust-native \
REACTOR_HTTP_CLIENT_MAX_RESPONSE_BYTES=262144 \
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

| Forwarding route | Existing local upstream fixture |
| --- | --- |
| `/api/v1/stock/native/small` | Small JSON |
| `/api/v1/stock/native/large` | JSON with a 128 KiB description |
| `/api/v1/stock/native/binary` | Binary bytes, including NUL and non-UTF-8 values |
| `/api/v1/stock/native/error` | HTTP 500 with its original body |

The handler returns `PreparedRequest.request().executeNativeResponse()` directly.
Do not call `getBody()`, decode/re-encode it, or close the response before returning
it: REST completion owns the transfer. Status, content type and end-to-end headers
remain upstream-owned. These fixed GETs have a 2-second timeout, no retries and no
automatic circuit-breaker wrapper. `/api/v1/stock/error` keeps its existing breaker.
Wrong transport, disabled outbound, disabled native TLS selection or a response
limit below 256 KiB fails startup before the REST application starts. TLS trust
and host verification remain transport responsibilities.

Upstream status is preserved with both native handle-completion capabilities.
Capability 1 uses the existing encoded-frame fallback when status `0` means
"preserve the owned native response status". Capability 2 supports that sentinel
on the direct handle path; it is an internal optimization, not a public contract
or published ABI version change. REST JNI ABI remains `29`. Keep the matching
current Java completion bridge even when using a capability-1 library.

The initial 2026-11-01 EmaTech run verified the capability-1 fallback over actual HTTP:
small/large/binary bodies, headers and upstream HTTP 500, plus the legacy decoder
and opt-in-off behavior. Core 59, sample contract 4 and live 1 tests passed, with
no skips. The later v13 capability-2 acceptance passed 69 selected tests with
zero skips, including real P02/P03 HTTP and threshold checks. Current
`CacheResponsesTest` passed separately: 9 tests, zero skips. REST JNI ABI stays
`29`; neither result is RSS/throughput acceptance.

## Reuse The Outbound Runtime

`NativeStockHandler` and the generated decoder client receive the same managed
`ReactorHttpClientRuntime`. They prepare fixed metadata once, not responses. Do
not call `fromProperties()` or close a runtime in a request handler; application
shutdown owns it. The current Rust outbound executor also shares matching worker
counts across native clients, without merging Hyper or agent executors. Separate
native clients keep their connection/TLS state and budgets; separate Java runtimes
still have their own completion workers. Creating more logical clients on the
injected runtime does not create another runtime/thread set.

The v13 EmaTech native socket suite passed 32 tests, zero skips, including
`NativeHttpTransportTest#slowClientDoesNotBlockOtherClientOnSharedIoExecutor`.
Two clients use matching one-worker outbound executors and separate completion
workers. While one origin is held behind a bounded latch, four fast-origin calls
complete. Closing the slow client terminates its pending call without stopping
the fast client's decoded or owned-native responses. This tests outbound API 1
progress/close isolation, not the inbound capability-2 completion branch. The
watchdog is not a latency target; strict scheduling fairness, RSS and throughput
remain separate acceptance gates. This run used v13, not the later v14 candidate.

Remote acceptance, run serially with matching workspace dependencies:

```sh
mvn -Poutbound -Dtest=NativeStockHandlerContractTest test
mvn -Poutbound -Dtest=NativeResponseForwardingLiveTest \
  -Dreactor.test.outbound-native-response=true \
  -Drust.lib.path=/opt/native/librust_hyper.so test
```

The first suite is JNI-free. The second starts a local fixture and sequential
decoder-only/native-enabled applications; it compares small/large/binary/error
responses and keeps the decoder route active. With a standalone JUnit console,
set `reactor.test.child-classpath` to the complete outbound classes/resources and
dependency classpath. These are contract checks, not RSS/throughput acceptance.

## Enable Native Token Rejection

Set `SAMPLE_EDGE_JWT_ENABLED=true` before starting the REST application. Startup
explicitly installs the generated `AuthHandler_EdgeJwtPolicies` before routes.
Without this setting, authentication stays in Java.

```sh
export SAMPLE_EDGE_JWT_ENABLED=true
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

In a third terminal, use the same test secret to create a local test token:

```sh
export REACTOR_SECURITY_JWT_HMAC_SECRET='test-only-012345678901234567890123456789'
TOKEN=$(mvn -q -Poutbound exec:java \
  -Dexec.mainClass=com.reactor.sample.outbound.TokenTool -Dexec.args=valid)
curl -i -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8080/api/v1/account/me
curl -i -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8080/api/v1/account/admin
curl -i -H 'Authorization: Bearer invalid' http://127.0.0.1:8080/api/v1/account/me
```

The valid reader gets 200 from `/me` and 403 from `/admin`. The invalid token gets
401 before Java. `TokenTool expired` produces a signed expired test token;
`TokenTool admin` produces an admin test token. This tool is not an identity server.
Keep valid-request validation and roles in Java. Never turn a protected route into
a public edge-cache route to make a benchmark faster.

With the generated installer, the built-in HS256 guard uses Rust's scoped token
proof instead of verifying the same signature twice. Java still checks expiry
at guard execution, identity and roles. Configuration drift fails startup; forged
headers cannot supply a proof. `/api/v1/account/async-me` demonstrates the same
guard on a `CompletionStage<RawResponse>` route. The proof is not propagated to
later application callbacks. Custom Java verifiers retain their original checks.

The private metrics endpoint exposes
`reactor_native_edge_jwt_signature_checks_total`,
`reactor_native_edge_jwt_proof_accepted_total` and
`reactor_native_edge_jwt_proof_rejected_total`.
A generated guard that accepts the native proof increments that counter, even
when a later role check returns 403. It is not an authorization-success count. Signature
checks need not match request counts because the bounded digest cache is reused.
Unexpected proof rejection deserves investigation; these counters are not user IDs.

## Response Body Ownership

The decoder path returns one owned body array per call. Completion metadata is separate;
Java does not unpack the body from another full response array. Existing `byte[]`,
String and DTO decoders work as before. Use the matching native binary from the
same source set; the startup probe checks the split-completion symbol.

The sample's `ProtectedStockClient.small()` and `heavy()` methods return only
the body. The native client does not create an extra `HttpClientResponse` or
body-mapping future on this path. It also avoids turning unused response headers
into Java objects. HTTP header validation and size limits still apply.

If you need status or response headers, declare
`CompletionStage<HttpClientResponse<byte[]>>` instead. That path preserves
headers. Both forms return an independently owned `byte[]`; business logic stays
in Java. This does not remove the JNI body copy entirely.

The completion worker starts parked. After a response, it uses the existing
native wait for a short activity gap; a new reply wakes it immediately. It parks
indefinitely again when genuinely idle. This adds no fixed request delay, new
timer or thread. No extra property is required.

The small and heavy methods have no parameters. Their generated native clients
prepare fixed URIs and headers once at startup, for both plain `StockClient` and
protected `ProtectedStockClient`. Responses are not retained; every call reaches
the stock service. Methods with parameters or contextual header providers use
dynamic preparation. A previous request's `traceparent` or user header is not
reused for another call. No new annotation or property is required.

## Check Path Parameters

The isolated sample also includes synchronous and asynchronous path examples:

```sh
curl 'http://127.0.0.1:8080/api/v1/account/path/alpha/beta'
curl 'http://127.0.0.1:8080/api/v1/account/async-path/%C4%B0zmir/%C3%87a%C4%9Fr%C4%B1'
```

The first returns `alpha|beta`. The second returns `İzmir|Çağrı` as UTF-8 text.
Both use ordinary `@PathVariable` parameters. The async method returns a
`CompletionStage<RawResponse>`. The JNI queue carries the already encoded path
text, rather than an inline eight-pair container. Parameterless jobs carry an
empty string with no path-buffer allocation. No application setting is needed.

## Choose Settings By Need

| Need | Complete setting and effect |
| --- | --- |
| Native HTTP without a breaker | `sample.outbound.breaker.enabled=false`; only `StockClient` is created |
| Dependency fault isolation | `sample.outbound.breaker.enabled=true`; only `ProtectedStockClient` is created |
| HTTPS upstream | Current matching native TLS transport, or `reactor.http-client.transport=jdk` for the decoder routes |
| Invalid HS256 traffic | `sample.edge.jwt.enabled=true`; requires the matching native feature and Java security |
| Inspect native counters locally | `sample.diagnostics.enabled=true`; enables `/api/v1/account/metrics`; do not expose it publicly |

The source file `src/outbound/resources/rust-spring.properties` shows all example
defaults. Start with `micro-rest`, nine logical call slots, eight connections and
one completion worker. One slot covers a still-running completion; its resources
cannot be freed before application continuations finish. The stock route admits eight operations and
waits at most 125 ms for admission. Overload can therefore return 503 by design.
Increasing a queue is not a substitute for upstream capacity.

For a measured c256 burst, the comparison recipe overrides
`reactor.rust.jni.queue-capacity=512` **equally for every transport**. It retains
one JNI worker, one CPU and a 128 MiB application limit. The ordinary `micro-rest`
default remains 128. Measure p99 and RSS before adopting that recipe; do not copy
it merely to hide errors. Keep request timeouts and bounded response sizes.

The capacity comparison also uses
`reactor.rust.route-budget.stock.route-admission.queue-timeout-ms=1000` equally
for both transports. This is separate from the 125 ms fail-fast example default.
It allows queued bursts to wait; it does not promise 125 ms tail latency.

The native 3 MiB byte budget limits transport reservations, not total container
RSS. See the [HTTP client guide](https://github.com/esasmer-dou/rust-java-rest/blob/master/platform/starter-http-client/README.md)
and [HS256 guide](https://github.com/esasmer-dou/rust-java-rest/blob/master/NATIVE_JWT.md)
for limits, cancellation, startup errors and unsupported features.
