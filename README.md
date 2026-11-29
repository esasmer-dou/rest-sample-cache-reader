# rest-sample-cache-reader

## Current Source

The `master` branch uses REST/platform `4.9.0`, cache `0.9.3` and model `0.5.3`.
Cache `0.9.3` speeds up synchronous reads by ID without changing keys or
requiring a refresh. The published sample tag `v0.8.3` still uses cache `0.9.2`.
Java business code and native ABIs are unchanged. Upgrade the aligned dependencies together.
[Cache upgrade notes](docs/CACHE_0.9.3.md) · [Sample 0.8.3 release notes](docs/RELEASE_NOTES_v0.8.3.md).

[English](README.md) | [Türkçe](README.tr.md)

## Compose

Use [Quick Start](#quick-start) if you only need the reader and a Redis connection.

To run all four samples together, keep their checkouts under one parent directory. Use JDK 21, Maven with access to the sample dependencies, and Docker Compose v2 with Linux containers. From the cache reader root, build the application JARs and copy their runtime dependencies:

```bash
mvn -f pom.xml clean package dependency:copy-dependencies -DincludeScope=runtime -DskipTests
mvn -f ../rest-sample-cache-writer/pom.xml clean package dependency:copy-dependencies -DincludeScope=runtime -DskipTests
mvn -f ../rest-sample-dubbo-provider/pom.xml -Pfull-provider clean package dependency:copy-dependencies -DincludeScope=runtime -DskipTests
mvn -f ../rest-sample-dubbo-consumer/pom.xml -Pfull-dubbo-consumer clean package dependency:copy-dependencies -DincludeScope=runtime -DskipTests
docker compose -f docker/compose/docker-compose.yml up --build --wait --wait-timeout 180
```

The stack starts PostgreSQL, Redis, and the four samples. The writer reads PostgreSQL and publishes to Redis. The reader serves the cached data. The consumer uses the Dubbo provider for database operations.

- Cache reader: [http://localhost:18081/app/readiness](http://localhost:18081/app/readiness).
- Dubbo consumer: [http://localhost:18082/app/ready](http://localhost:18082/app/ready).
- If either port is in use, set `READER_PORT` or `CONSUMER_PORT` before starting Compose.

Stop the stack with `docker compose -f docker/compose/docker-compose.yml down`. This keeps the local PostgreSQL volume. Use the [provider's Docker guide](https://github.com/esasmer-dou/rest-sample-dubbo-provider/blob/master/docker/README.md) when you only need the provider and PostgreSQL.

## Start Here: Versions

The real projection read flow supports optional versioned L1 and owned JSON bodies. Separate profiles demonstrate public edge policies, native views, JWT, tracing, shared slabs and outbound HTTP. The default remains a Redis-only read service.

[Usage guide](docs/functional-operations.md) · [Release notes](docs/RELEASE_NOTES_v0.8.3.md)

Feature, run and error map: [Usage examples](docs/functional-operations.md).

Optional example: [Read a Rust-owned binary buffer and produce JSON](NATIVE_VIEW.md).
The separate `native-view` build does not change the default Redis reader.

Optional example: [Generated outbound HTTP, circuit breakers and native HS256](OUTBOUND.md).
The separate `outbound` build does not connect to Redis.

Optional example: [Public-key JWT and bounded token caching](JWT_SECURITY.md).
The separate `jwt-security` build uses REST/security only; the default Redis reader is unchanged.

Optional example: [Trace a request across HTTP services](TRACE_PROPAGATION.md).
The separate `trace-propagation` build demonstrates W3C parent IDs and retry header preservation.

Optional example: [Return raw Redis JSON through bounded shared native storage](SHARED_SLAB.md).
The separate `shared-slab` build keeps Java handlers. OpenJ9 uses JNI slab; qualified HotSpot can select FFM.
It does not replace versioned projection reads or change the default reader.

Optional native package: [Use only HTTP + Redis native capabilities](NATIVE_REST_REDIS.md).
The `native-rest-redis` source profile requires matching candidate classifier JARs.
The ordinary full package stays the default.

A small REST application that reads ready JSON snapshots from Redis.

- HTTP runs on `rust-java-rest`.
- Redis I/O runs in Rust through `java-rust-cache`.
- Java keeps the handler and business flow.
- This application does not connect to PostgreSQL.
- This application does not write to Redis.

Current versions on `master`: `rust-java-rest:4.9.0`, `java-rust-cache:0.9.3`, `rust-sample-model:0.5.3`.

## Read This First

Choose this sample when Redis already contains versioned UTF-8 JSON snapshots and the REST service
only reads them. Do not start here for read-through database access, cache writes, or ad-hoc Redis
key composition.

| Goal | Go to |
| --- | --- |
| Run it locally | [Quick Start](#quick-start) |
| Pick standalone, Sentinel, or Cluster | [Choose the Redis mode](#choose-the-redis-mode) |
| Change only application settings | [Configuration](#configuration) |
| Reuse frequently requested JSON in this process | [Optional L1 reads](#optional-l1-reads) |
| Serve an explicitly public product catalog with Rust edge policies | [Public catalog source example](docs/public-edge.md) |
| Enable Glowroot telemetry | [Glowroot Telemetry](#glowroot-telemetry) |
| Diagnose a failure | [Common problems](#common-problems) |

The POM uses `rust-java-platform-parent` and one `rust-java-starter-cache-reader` dependency. The
parent aligns REST, cache, DSL-JSON, codegen, and build-gate versions. Code generators stay on the
compiler path; they are not packaged as runtime classes.

## Current Checkout

This update aligns the platform with REST `4.9.0` and optional agent `0.7.1`.
Use the native file packaged with the dependency you selected. Do not mix older SO/DLL files.
Business code, URLs and configuration keys stay the same. Telemetry remains disabled by default.
The HTTP micro memory gate does not guarantee the same overhead for a database job or a richer profile.

Version `0.8.3` uses platform parent `4.9.0`. Rebuild the application with the aligned
dependencies. See [release notes](docs/RELEASE_NOTES_v0.8.3.md). Runtime settings and URLs are unchanged.

- `@EnableRustCache` creates one managed native cache lifecycle.
- `@GenerateProjectionReader` generates the bound customer read implementation.
- The application starts with `@ReactorApplication`; the handwritten reader module is removed.
- Redis keys, projection namespaces, REST URLs, and read-only behavior are unchanged.
- REST uses the `29/7/6/6` ABI line. The cache package verifies its own Redis ABI `6` contract.

The optional Glowroot micro telemetry plane is available through the aligned REST `4.9.0` runtime.
It is disabled by default. Enable it only when this service must send bounded HTTP and native Redis
timings to an existing Glowroot Central deployment. No handler or projection code changes.

## Declarative Flow

| You write | Generated or managed for you | Not created in this process |
| --- | --- | --- |
| Projection read contract | Bound projection reader | Redis write pool |
| REST handler | Constructor wiring and route invoker | PostgreSQL connection pool |
| Namespace properties | Cache lifecycle and key plan | Scheduler and distributed lock |
| Readiness dependency | Bounded readiness probe | Full object graph for ready JSON |

Copy the application annotation, the projection contract, and the handler. Do not copy manual
`RustCache` construction or Redis key concatenation into business code.

## Start Here

Use this sample when another process already publishes a Redis read model.

A snapshot is a prepared, versioned data set stored in Redis.

```text
PostgreSQL -> cache writer -> Redis -> this reader -> HTTP client
```

```mermaid
flowchart LR
    W["Cache writer"] --> R["Versioned JSON in Redis"]
    R --> NR["Native Redis reader"]
    NR --> J["Java handler"]
    J --> H["Rust HTTP response"]
```

If you need to build the snapshots, start with
[`rest-sample-cache-writer`](https://github.com/esasmer-dou/rest-sample-cache-writer).

## Quick Start

### 1. Publish sample data

Follow the writer quick start. It starts the required containers and publishes the customer snapshots.

### 2. Start this reader

Run from this repository:

```powershell
$env:GITHUB_PACKAGES_TOKEN="YOUR_TOKEN_WITH_READ_PACKAGES"

mvn -q `
  "-Dserver.port=18080" `
  "-Dreactor.cache.redis.host=127.0.0.1" `
  "-Dreactor.cache.redis.port=16379" `
  clean compile exec:java
```

The default application class is already configured in `pom.xml`.

### 3. Call the API

```powershell
curl.exe http://127.0.0.1:18080/app/health
curl.exe http://127.0.0.1:18080/app/readiness
curl.exe http://127.0.0.1:18080/api/v1/cache/customers/1
curl.exe "http://127.0.0.1:18080/api/v1/cache/customers/by-customer-no?customerNo=CUST-1002"
curl.exe http://127.0.0.1:18080/api/v1/cache/customers/segments/pilot
curl.exe http://127.0.0.1:18080/api/v1/cache/customers/statuses/active
curl.exe http://127.0.0.1:18080/api/v1/cache/customers/campaigns/retention/candidates
curl.exe http://127.0.0.1:18080/api/v1/cache/customers/meta
```

`/app/health` only checks the process. `/app/readiness` also checks whether the Redis snapshot exists.

## Main Endpoints

| Endpoint | Returns |
|---|---|
| `GET /api/v1/cache/customers/{id}` | One customer snapshot |
| `GET /api/v1/cache/customers/by-customer-no?customerNo=...` | One customer by business number |
| `GET /api/v1/cache/customers/segments/{segment}` | Customers in a segment |
| `GET /api/v1/cache/customers/statuses/{status}` | Customers with a status |
| `GET /api/v1/cache/customers/campaigns/{campaign}/candidates` | Campaign candidates |
| `GET /api/v1/cache/customers/meta` | Snapshot metadata |
| `GET /api/v1/cache/customers/cache-metrics` | Cache metrics as JSON |

## Choose the Redis Mode

| Environment | Set |
|---|---|
| Local Redis | `reactor.cache.redis.topology=standalone` |
| Redis Sentinel | `reactor.cache.redis.topology=sentinel` plus Sentinel nodes and master name |
| Redis Cluster | `reactor.cache.redis.topology=cluster` plus cluster nodes |

The reader is intentionally read-only:

```properties
reactor.cache.redis.access-mode=read-only
```

Do not enable write capacity in this process unless the application also owns a write use case.

## Configuration

The application reads configuration in this order:

1. `src/main/resources/rust-spring.properties`
2. Files passed through `reactor.config.file` or `REACTOR_CONFIG_FILE`
3. JVM `-D...` values and supported environment variables

Use the local defaults first:

```properties
server.port=8080
reactor.runtime.profile=micro-rest
sample.cache.customer.namespace=crm.customer
reactor.cache.redis.host=127.0.0.1
reactor.cache.redis.port=6379
```

Use the production overlay in a deployment:

```powershell
java "-Dreactor.config.file=src/main/resources/config/production.properties" ...
```

Use advanced tuning only after measuring latency, rejected requests, and process memory (RSS):

```powershell
java "-Dreactor.config.file=src/main/resources/config/production.properties;src/main/resources/config/advanced-tuning.properties" ...
```

| File | Purpose |
|---|---|
| `rust-spring.properties` | Small local defaults |
| `config/production.properties` | Safe production limits and timeouts |
| `config/advanced-tuning.properties` | Route limits, native trim, and namespace overrides |
| `config/l1.properties` | Optional bounded detail/segment L1 storage; disabled in the base configuration |

Reader and writer namespaces must match. If the writer publishes `crm.customer.campaign`, the reader must use the same campaign namespace.

### Optional Async Detail and Segment Reads (Current Source)

The sample keeps synchronous ID and segment HTTP handlers as its default.
The generated reader also offers `customerAsync` and `segmentAsync`. Choose these
methods explicitly when you want to release the JNI worker during the Redis wait.
Return `CompletionStage<ResponseEntity<?>>` from that handler, as shown below.
Rust waits for Redis on its separate runtime. Java keeps the handler, response
policy and business decisions.

```java
@ProjectionIdRead(projection = "detail")
CompletionStage<CacheReadResult> customerAsync(long id);

// Inside a controller with the generated reader injected as `reads`:
@GetMapping("/{id}")
public CompletionStage<ResponseEntity<?>> customer(@PathVariable("id") long id) {
    return reads.customerAsync(id).thenApply(result -> CacheResponses.reply(
            result, "customer_not_cached", "customer_cache_not_ready", false));
}
```

Use `java.util.concurrent.CompletionStage` and the existing framework annotations,
cache result, HTTP response and `CacheResponses` imports. These are contract and
controller fragments, not methods in the same class. Preserve your selected error
policy in place of `false`. Do not block with `join()`/`get()` or add an executor
per request. Keep the completion function short. Limits and timeouts still reject
overload; async is not an unbounded queue. L1 remains optional. This async result
path copies an L1 hit into a defensive byte array instead of transferring a pin.

This is a source-checkout change, not a feature of the published `0.8.2` sample or
cache `0.9.2` package. Use aligned sources until the next package is published.
No profile silently changes the handler return type. Async is not automatically
faster or smaller: the one-CPU detail/segment comparison did not pass the RPS,
p99 and memory limits. Keep the synchronous default unless an equal-budget test
of your workload supports the async choice. Completion stages and their shared
Java timeout timer also have a cost; Redis I/O remains in Rust.

### Native Deferred Reads (Source Only)

The current reader contract also exposes `customerDeferred` and `segmentDeferred`.
Use `CacheResponses.deferred(...).reply(...)` to hand the payload GET to the
native HTTP lifecycle. Create the policy once when constructing the controller.
Unlike the `CompletionStage` example above, this path does not return a Java
future or deliver the Redis payload through a Java callback. Business decisions
remain in the Java handler. Version lookup may still use the existing bounded
metadata read; this is not a claim that every Redis operation is deferred.

To try it on `/api/v1/cache/customers/{id}` and
`/api/v1/cache/customers/segments/{segment}`, set these startup properties:

```properties
sample.errors.common-contract=true
sample.cache.customer.native-deferred-http-enabled=true
```

The common error contract is required to preserve the HTTP 503 dependency
response. Routes with L1 enabled keep their existing reader and ownership path.
Other routes are unchanged. The option is off by default and requires aligned
current cache, REST and native builds, including the new JNI exports.
The published package and SO/DLL do not yet contain this path. Do not enable it
by replacing only the Java classes. Its p99 acceptance remains open.
See [the cache API example](https://github.com/esasmer-dou/java-rust-cache/blob/master/README.md#native-deferred-http-reads-source-only)
for the one-pass ownership and response-policy rules.

### Synchronous Redis Reads

On the synchronous API, the Java handler waits for Rust to finish a Redis read. A single JNI worker can
therefore leave the second Redis connection idle. Keep one worker for the
memory-first `micro-rest` starting configuration. Only test a second worker if
requests queue while the reader has spare CPU:

```properties
reactor.rust.jni.workers=2
reactor.rust.jni.queue-capacity=128
reactor.cache.redis.read-connections=2
```

This overlaps two I/O waits. It does not add a response cache or move business
logic out of Java. The general `micro-rest` profile still uses one JNI worker.
Do not increase the queue to compensate for a slow Redis server.
Two workers are not automatically faster at the tail. At a one-CPU container
limit, parallel work can exhaust the CPU quota and increase p99 and peak RSS.
If that happens, return to `reactor.rust.jni.workers=1`; do not adopt the setting
based on RPS alone.

| Observation | What to check |
|---|---|
| Reader CPU is low, but requests wait | JNI worker count and Redis read connections together |
| Both reader and writer slow down | Redis CPU quota, network time and Redis command time |
| Redis is CPU-throttled | Redis capacity first; more reader threads cannot remove this limit |
| RSS rises after changing workers | Compare load RSS and startup/warmup peak RSS, not only idle memory |

Keep reader CPU, payloads and load identical when comparing settings. Redis must
have the same capacity in both runs. A larger Redis CPU limit is a dependency
capacity change, not a framework code optimization. Check RPS, p99 and memory
together before adopting the recipe.

## Optional L1 Reads

L1 was first introduced in sample `0.8.0` with cache `0.9.0` and REST/platform `4.8.0`.
For the current source, use cache `0.9.3`, REST/platform `4.9.0` and their packaged
native library. Dependency access is described below; L1 remains opt-in.

Use L1 when the same customer or segment is requested often. Redis remains the source
of the versioned snapshot. A hit avoids fetching the JSON from Redis again. Java
handlers, validation and response codes do not change. This is not a Rust edge bypass.

The sample contract allows L1 selection at build time:

```java
@GenerateProjectionReader(
    rootPrefix = "sample.cache.customer",
    generatedName = "CustomerCacheReader",
    restBean = true,
    allowL1 = true)
public interface CustomerCacheService {
    @ProjectionIdRead(projection = "detail")
    CacheReadValue customerValue(long id);
}
```

The `0.8.3` ID and segment handlers pass `CacheReadValue` to
`CacheResponses.reply(value, missCode, notReadyCode, COMMON_ERRORS)`. The explicit
boolean preserves `sample.errors.common-contract=false` (legacy JSON) or `true`
(problem details). It overrides the helper's three-argument startup policy
`reactor.cache.http.problem-details=false`; that setting does not change this sample.
The published `valueJson(...)` / `valueProblem(...)` helpers remain available.
With L1 disabled, this forwards the Redis byte array as a raw response. No snapshot
wrapper is created. With L1 enabled, the value carries an owned snapshot.
The response writer releases its pin after writing or cancellation. Do not close it
after handing it to the response helper. Existing result/snapshot APIs still work.

The existing [CustomerCacheHandler](src/main/java/com/reactor/sample/cache/reader/handler/CustomerCacheHandler.java)
uses this adapter; `COMMON_ERRORS` is its startup-selected error-contract flag:

```java
private static ResponseEntity<?> valueResponse(CacheReadValue value, String missCode) {
    return CacheResponses.reply(value, missCode, "customer_cache_not_ready", COMMON_ERRORS);
}
```

The other projection routes use the same helper's `CacheReadResult` overload;
no new endpoint or response format is required.

The normal startup still uses Redis-only readers. To enable L1 for detail and segment:

```powershell
mvn -q `
  "-Dreactor.config.file=src/main/resources/config/l1.properties" `
  "-Dreactor.cache.redis.host=127.0.0.1" `
  "-Dreactor.cache.redis.port=16379" `
  compile exec:java
```

| Setting in this overlay | Effect |
| --- | --- |
| `sample.cache.customer.detail.l1.max-entries=16` | Keeps up to 16 detail entries in a fixed slab. |
| `sample.cache.customer.detail.l1.max-entry-bytes=2048` | Caches detail payloads up to 2 KiB locally. |
| `sample.cache.customer.segment.l1.max-entries=4` | Keeps up to four segment entries. |
| `sample.cache.customer.segment.l1.max-entry-bytes=32768` | Caches segment payloads up to 32 KiB locally. |
| `sample.cache.customer.detail.l1.max-bytes=65536` | Caps detail slab plus estimated metadata. |
| `sample.cache.customer.segment.l1.max-bytes=163840` | Caps segment slab plus estimated metadata. |
| `sample.cache.customer.detail.l1.max-age-ms=1000` | Refetches an expired detail entry. Segment uses the same 1000 ms age. |
| `sample.cache.customer.segment.l1.max-age-ms=1000` | Refetches an expired segment entry. |
| `sample.cache.customer.detail.l1.max-key-chars=256` | Limits the stored detail/index key to 256 UTF-16 units. |
| `sample.cache.customer.segment.l1.max-key-chars=256` | Applies the same key bound to segment entries. |
| `sample.cache.customer.l1.max-entries=0` | Leaves projections disabled unless they have their own enabled setting. A JVM/global runtime override of 0 disables all of them. |
| `sample.cache.customer.version-cache-ms=1000` | Checks the snapshot version at most once per second in sequential reads. Concurrent expired readers may each check it. |

The two slabs total about 0.17 MiB per process/replica. This is storage, not the application's total RSS.
Status, campaign and metadata remain Redis-only. Payloads above the entry limit bypass
L1; they do not become errors.

These limits size the cache, not the HTTP response. If your customer JSON regularly
exceeds 2 KiB, increase both `sample.cache.customer.detail.l1.max-entry-bytes` and
`sample.cache.customer.detail.l1.max-bytes`. For example, `8192` and `196608` allow
16 entries of up to 8 KiB. For larger segment lists, use
`sample.cache.customer.segment.l1.max-entry-bytes=131072` together with
`sample.cache.customer.segment.l1.max-bytes=655360`. This reserves more local memory.
Keep the smaller recipe when larger replies are rare; they still return through Redis.

By default, an L1 `CacheReadValue` response uses the managed snapshot producer.
Bytes are copied from the slab to the native HTTP response buffer without a Java
payload array. A capacity retry retains the same snapshot; it does not replay the
Java handler. Rust retains the resulting response bytes until sending ends.
The original `CacheReadResult` getters still return independent byte arrays.

### Opt-In Native Snapshot Transfer

K-001: JNI. `reactor.cache.http.native-snapshot-enabled=false` remains the default
in both the base settings and `config/l1.properties`. Enabling L1 alone does not
enable native snapshot transfer. To select it explicitly at startup:

```powershell
mvn -q `
  "-Dreactor.config.file=src/main/resources/config/l1.properties" `
  "-Dreactor.cache.http.native-snapshot-enabled=true" `
  compile exec:java
```

The existing detail (`/api/v1/cache/customers/{id}`) and segment
(`/api/v1/cache/customers/segments/{segment}`) handlers already use
`CacheReadValue` and `CacheResponses.reply(...)`; no new route is needed. For a
direct-backed L1 snapshot at least `65536` bytes long, a matching REST 29 / Redis 6 native library with the
borrowed-snapshot exports transfers its existing pin to Hyper through a small
one-shot handle. The payload is not copied into the Java/JNI output buffer. This
is not zero-copy networking: the socket/TLS stack may still copy bytes.

Small replies stay on the managed direct-copy path even when transfer is enabled.
The startup setting `reactor.cache.http.native-snapshot-min-bytes=65536` controls
this guard. The corresponding environment variable is
`REACTOR_CACHE_HTTP_NATIVE_SNAPSHOT_MIN_BYTES`. It does not change the L1 entry-size
limits. The supplied small detail/segment recipe therefore stays on the copy path.
The threshold is conservative, not a measured break-even point. Test larger
payloads before selecting native transfer for production. A value of `0` forces
nonempty eligible snapshots through the transfer attempt for diagnostics; it is
not the recommended production setting. Empty bodies always keep the copy path.

An in-flight body keeps its immutable slab bytes pinned across TTL expiry,
eviction attempts, version refresh and reader close. Hyper releases its pin when
it finishes consuming the body or drops it after a disconnect/error; this does
not mean the client application has acknowledged receipt. Pinned slots cannot
be overwritten. If every candidate slot is pinned, L1 insertion is skipped and
the existing remote/heap response path remains available. Slow clients can pin
capacity longer; retain the configured admission, response-byte, connection and
timeout limits. After requests drain, `active_borrows` must return to zero.

The response-byte budget stays reserved until the last transport reference is
released, not just until the handler returns. The updated native source keeps
that budget and the borrowed snapshot in one owner. No controller change is
needed. This reduces internal owner allocations, not the configured L1 capacity.
The updated native runtime also releases a synchronous handler's native response
if its HTTP request is cancelled before delivery. This includes a result already
waiting in the completion channel. Application code must not release it again.

Heap snapshots, L1-disabled reads and older libraries without these exports keep
the existing raw/managed copy path. Miss, stale and not-ready policies, UTF-8
bytes, Java handlers/authentication and JSON formats do not change. Do not close
or reuse a transferred snapshot in application code. The helper/framework owns
cleanup. Set `-Dreactor.cache.http.native-snapshot-enabled=false` and restart to
roll back without disabling L1. No per-request setting lookup or generic owner
wrapper is added.

```sh
mvn -f java-rust-cache/pom.xml -Dtest=NativeSnapshotHttpTest \
  -Dreactor.test.native-snapshot-http=true \
  -Drust.lib.path=/absolute/path/to/fresh/librust_hyper.so test
```

The fixture starts isolated JVMs with transfer disabled/enabled and starts Hyper
on an ephemeral port, accessed through loopback. The existing server binds
`0.0.0.0`; keep the test pod isolated. It needs the matching REST+Redis binary,
not a running Redis server. Its HTTP/2 peer advertises a zero stream window, so cache
refresh/eviction occurs while Hyper definitely owns the body, independent of TCP
buffer timing. It then verifies complete UTF-8 bytes or reads a prefix and resets
the connection while the remaining body is still pinned.
A second pin on the same L1 slot detects both leaks and double release. This is
a lifecycle gate, not an RSS or throughput acceptance result.

With L1 disabled, the current value route returns the Redis `byte[]` as a raw body,
without a snapshot wrapper. Explicit `customerSnapshot(...)` / `segmentSnapshot(...)`
calls are a separate ownership API and still create small ownership objects in Redis-only mode.
L1 trades local memory for fewer Redis reads. It is not a guaranteed RSS reduction.
Keep the normal Redis-only configuration when minimum memory matters most.

| Your use case | Choose |
| --- | --- |
| Return prepared JSON through the current source HTTP routes | `CacheReadValue` and `CacheResponses.reply(..., COMMON_ERRORS)` |
| Explicitly own a snapshot in custom code | `CacheReadSnapshot` and `CacheResponses.ownedJson(...)` |
| Inspect or modify JSON bytes in Java | The existing `CacheReadResult` getters |

Alternative explicit-ownership example inside your own controller (not the current handler implementation):

```java
@GetMapping("/{id}")
public ResponseEntity<?> customer(@PathVariable("id") long id) {
    return CacheResponses.ownedJson(
        customerCache.customerSnapshot(id),
        "customer_not_cached", "customer_cache_not_ready");
}
```

The helper takes ownership. The writer releases it after writing, on error, or when
a retained native buffer retry is aborted. A too-small buffer keeps the same snapshot
for retry; the Java handler does not run again. Do not reuse one snapshot for another
HTTP request. Close it yourself if you obtain it but decide not to return it.
Do not put a snapshot returned through `ownedJson(...)` in a controller-level
try-with-resources block: that would close it before the framework writes the response.
The same URI, UTF-8 content and error contract are preserved. A matching REST runtime
is required; an older native runtime without buffered-result retry fails closed on
owned-body overflow rather than replaying business logic.

L1 age is not Redis TTL. A newly published snapshot becomes visible after the configured
version-check interval. Use `version-cache-ms=0` if every read must check the version;
that still allows L1 payload reuse, but requires a Redis version read on every call.
Source failures are not silently converted into stale responses. Do not choose L1 for
data that cannot tolerate the selected version-check interval.
Keep the L1 age shorter than the snapshot TTL. L1 does not check Redis key expiry on
every hit. If deletion/expiry must be reflected on every read, keep that projection Redis-only.

To disable L1 while keeping the overlay, add
`-Dsample.cache.customer.l1.max-entries=0`, or set
`SAMPLE_CACHE_CUSTOMER_L1_MAX_ENTRIES=0`. To check that L1 is actually used:

```powershell
curl.exe http://127.0.0.1:8080/api/v1/cache/customers/cache-metrics
```

The new `l1` object reports `enabled_projections`, `hits`, `misses`, `slab_bytes`
and `active_borrows`. After requests have drained, `active_borrows` should be zero.
Closing the managed generated reader drops its L1 storage ownership. The Redis client
has its own lifecycle. See the [L1 contract](https://github.com/esasmer-dou/java-rust-cache/blob/master/docs/versioned-l1.md)
for freshness, lease and memory limits.

## Glowroot Telemetry

This application runs on Rust-Java REST. It does not need a Spring starter or a separate agent
runtime dependency. Telemetry is disabled by default. When enabled, HTTP routes and native Redis
read timings are collected inside the same Rust runtime. Handler and projection code do not change.

This sample already uses the platform `4.9.0` with Glowroot ABI `6`. The optional
`java-rust-glowroot-agent:0.7.1` JAR is needed only when you want `-javaagent` syntax; the embedded
REST telemetry runtime does not require a separate agent dependency:

```xml
<parent>
  <groupId>com.reactor</groupId>
  <artifactId>rust-java-platform-parent</artifactId>
  <version>4.9.0</version>
  <relativePath/>
</parent>
```

Add these values to `rust-spring.properties` for local use:

```properties
reactor.glowroot.enabled=true
reactor.glowroot.profile=micro
reactor.glowroot.collector.address=http://127.0.0.1:8181
reactor.glowroot.agent.id=cache-reader-local
reactor.glowroot.application.name=rest-sample-cache-reader
reactor.glowroot.http.sample-rate=256
reactor.glowroot.trace.capacity=0
```

If you explicitly set `reactor.native.capabilities`, include every required surface:

```properties
reactor.native.capabilities=http,redis,glowroot
```

Supply the same settings through environment variables in Kubernetes:

```yaml
env:
  - name: REACTOR_GLOWROOT_ENABLED
    value: "true"
  - name: REACTOR_GLOWROOT_PROFILE
    value: "micro"
  - name: REACTOR_GLOWROOT_COLLECTOR_ADDRESS
    value: "http://glowroot-collector.observability.svc.cluster.local:8181"
  - name: REACTOR_GLOWROOT_AGENT_ID
    valueFrom:
      fieldRef:
        fieldPath: metadata.name
  - name: REACTOR_GLOWROOT_APPLICATION_NAME
    value: "rest-sample-cache-reader"
```

Check the local agent state after startup:

```powershell
curl.exe http://127.0.0.1:18080/diagnostics/glowroot
```

| Need | Profile | Use |
|---|---|---|
| Normal production traffic | `micro` | HTTP, Redis, RSS, thread, and exporter health |
| Heap or GC investigation | `jvm` | Enable temporarily on one pod |
| SQL timing | Do not use | This reader does not connect to PostgreSQL |
| Error and JVM investigation | `full` | Use for a short incident window |
| Thread or heap output | `diagnostic` | Use only for an authorized operation |

Keep the default when telemetry is not required:

```properties
reactor.glowroot.enabled=false
```

See the
[`java-rust-glowroot-agent`](https://github.com/esasmer-dou/java-rust-glowroot-agent/blob/master/README.md)
guide for runtime profile switching and the complete property reference.

## Code Map

| File | Why it matters |
|---|---|
| `RestSampleCacheReaderApplication.java` | Enables generated REST and Rust cache lifecycle |
| `CacheReaderConfiguration.java` | Declares only the readiness endpoint bean |
| `CustomerCacheService.java` | Declares projection reads; its implementation is generated |
| `CustomerCacheHandler.java` | Exposes REST endpoints |
| `rust-spring.properties` | Local settings |

ID and segment routes use `CacheReadValue`; other cache routes use `CacheReadResult`
and raw JSON responses. Neither rebuilds a large Java object tree. See the L1 section
for the Redis-only byte-array path versus owned native response handling.

The application does not create `RustCache`, bound projections, or handlers by hand. `@EnableRustCache`
owns native cache startup/shutdown. `@GenerateProjectionReader` binds projection and index names once
at startup. `@ReactorApplication` and constructor injection connect the generated reader to the REST
handler. These helpers are build-time generated and do not add request-time reflection.

## Maven Package Access

GitHub Packages requires a token with `read:packages`. The token also needs access to the private shared sample repositories.

Add these server IDs to `~/.m2/settings.xml`:

```xml
<servers>
  <server>
    <id>github-rust-java-rest</id>
    <username>YOUR_GITHUB_USERNAME</username>
    <password>${env.GITHUB_PACKAGES_TOKEN}</password>
  </server>
  <server>
    <id>github</id>
    <username>YOUR_GITHUB_USERNAME</username>
    <password>${env.GITHUB_PACKAGES_TOKEN}</password>
  </server>
  <server>
    <id>github-rust-sample-model</id>
    <username>YOUR_GITHUB_USERNAME</username>
    <password>${env.GITHUB_PACKAGES_TOKEN}</password>
  </server>
</servers>
```

If Maven returns `401`, check the token, repository access, environment variable, and server IDs.

## Common Problems

| Symptom | Check |
|---|---|
| `401 Unauthorized` during Maven build | GitHub token and `settings.xml` server IDs |
| Readiness is `DOWN` | Run the writer and check the `meta` snapshot |
| Endpoint returns cache miss | Reader and writer data-group namespaces |
| Not-ready returns `404` or `503` | Default legacy contract uses `404`; opt-in common errors use `503`. See the [error map](docs/functional-operations.md#http-error-map) |
| Redis timeout | Redis address, connection mode, and timeout values |
| Native library cannot load in a container | Use a writable `reactor.cache.native.extract-dir` |
| Glowroot data is missing | Check `enabled`, collector address, agent id, and `/diagnostics/glowroot` |

## Production Checklist

- Keep `reactor.cache.redis.access-mode=read-only`.
- Keep reader and writer namespace names identical.
- Make readiness fail when the required `meta` snapshot or Redis dependency is unavailable.
- Bound Redis connections, max in-flight reads, response bytes, HTTP connections, and route admission.
- Use Sentinel or Cluster when one Redis node is not an accepted availability boundary.
- Run mixed endpoint c64/c256 load, p99, `503`, RSS, Redis restart/failover, and post-idle checks.
- Do not deserialize prepared JSON into DTOs only to serialize the same body again.
- Start agent use with `micro`; raise profiles only for short, authorized investigations.

## Glossary

| Term | Meaning |
| --- | --- |
| Snapshot | One consistently published version of a prepared read model |
| Namespace | Stable prefix that separates one projection family from another |
| Projection | Cache shape prepared for one endpoint or query family |
| Read-only mode | Native Redis write resources are not created in this process |
| Readiness | Whether the application can serve real traffic with its required dependencies |
| Telemetry profile | The bounded data and resource surface currently enabled in the agent |

## More Detail

- [Turkish user guide](docs/USER_GUIDE.tr.md)
- [Turkish PDF guide](docs/rest-sample-cache-reader-user-guide.tr.pdf) (earlier snapshot; use Markdown for these corrections)
- [Production settings](src/main/resources/config/production.properties)
- [Advanced tuning](src/main/resources/config/advanced-tuning.properties)
- [v0.8.0 release notes](docs/RELEASE_NOTES_v0.8.0.md)
