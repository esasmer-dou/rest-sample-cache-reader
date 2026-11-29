# Optional REST + Redis Native Package

[English](NATIVE_REST_REDIS.md) | [Türkçe](NATIVE_REST_REDIS.tr.md)

Use this candidate when the service only exposes HTTP and reads Redis. Java
handlers, projection settings and Redis connection settings stay the same.
The ordinary full package remains the default.

## Choose The Package

| Service needs | Package |
| --- | --- |
| HTTP and Redis only | Explicit `rest-redis` candidate |
| Dubbo, Glowroot, WebSocket, JWT, edge cache, outbound HTTP or shared slab | Ordinary full package |

The candidate removes unused native features. It does not cache every response,
change the payload or replace Java business logic. Smaller native files do not
guarantee the same reduction in process RSS.

## Verified Evidence And Limits

Clean Native Build CI run `43840542141` on November 16, 2026, at revision
`0fa06147cdf488025f2be320f2714ecdca5bf04d` passed all four cross-builds:
Linux x64, Linux ARM64, Windows x64 and macOS ARM64 with `compile_only=true`. The
`rest-redis-distribution` provides `rest/native` and `cache/native` overlays;
Linux candidates retain the GLIBC `2.17` floor.

The actual Maven classifier gate has passed with four-platform packaged
provenance in both resolved REST and cache candidate JARs. Runtime evidence
remains Linux x64 only; metadata stays `runtime.verified=false`. This does not
claim Windows/ARM64 runtime acceptance, a published release or new versions.
The Linux x64 sample/Redis A/B ran three pairs. Load RSS fell by 5.46-10.23 MiB;
all memory and p99 gates passed. Six of twelve RPS comparisons failed the
0.98x minimum, so overall performance acceptance remains open. Keep the
ordinary full package as the default. Choose this candidate only after
checking the same gates with your application's routes and CPU limits.

## Build With Matching Candidate JARs

The source versions are REST `4.8.2` and cache `0.9.2`, matching this sample's
platform parent. These are not new published version announcements. Keep the
matching parent, BOM, starters, Maven plugin and codegen artifacts available as
for the ordinary source build.

Stage the verified CI `rest-redis-distribution` under
`artifacts/native-rest-redis` in the workspace containing the three checkouts.
Keep its `distribution.json`, root provenance and platform sidecars intact. Run
these producer commands from that workspace, not from the sample directory:

```powershell
$distribution = (Resolve-Path "artifacts/native-rest-redis").Path
mvn -B -ntp -f rust-java-rest/pom.xml -Pnative-rest-redis -DskipTests "-Dreactor.native.rest-redis.dir=$distribution/rest/native" clean install
mvn -B -ntp -f java-rust-cache/pom.xml -Pnative-rest-redis -DskipTests "-Dreactor.native.rest-redis.dir=$distribution/cache/native" clean install
```

Each producer profile attaches its `rest-redis` JAR and verifies its candidate
contract during packaging. `install` makes both classifiers available in that
machine's local Maven repository; it does not publish them remotely. Full native
resources remain separate. `-DskipTests` is not runtime or performance evidence.

The sample's `native-rest-redis` profile already applies the dependency selection
below. It amends the existing starter dependency; do not add another copy or
duplicate these dependencies when using the profile:

```xml
<dependencies>
  <dependency>
    <groupId>com.reactor</groupId>
    <artifactId>rust-java-starter-cache-reader</artifactId>
    <exclusions>
      <exclusion><groupId>com.reactor</groupId><artifactId>rust-java-rest</artifactId></exclusion>
      <exclusion><groupId>com.reactor</groupId><artifactId>java-rust-cache</artifactId></exclusion>
    </exclusions>
  </dependency>
  <dependency>
    <groupId>com.reactor</groupId>
    <artifactId>rust-java-rest</artifactId>
    <version>${rust-java-rest.version}</version>
    <classifier>rest-redis</classifier>
  </dependency>
  <dependency>
    <groupId>com.reactor</groupId>
    <artifactId>java-rust-cache</artifactId>
    <version>${java-rust-cache.version}</version>
    <classifier>rest-redis</classifier>
  </dependency>
</dependencies>
```

Remove direct ordinary runtime dependencies and exclude any other transitive
paths to unclassified or `core-runtime` full JARs. Keep the inherited compiler
configuration: REST and cache `codegen` classifiers belong only on
`annotationProcessorPaths`, not the runtime classpath. They stay `codegen`, not
`rest-redis`.

After installing the candidate JARs, run from this sample's root:

```sh
mvn -B -ntp -Pnative-rest-redis clean verify
mvn -B -ntp -Pnative-rest-redis dependency:tree -Dincludes=com.reactor:rust-java-rest,com.reactor:java-rust-cache
mvn -B -ntp -Pnative-rest-redis exec:java -Dreactor.native.capabilities=http,redis
```

The separate output directory is `target-rest-redis`. The dependency tree must
contain the `rest-redis` classifier for both libraries, not their ordinary JARs.
If Maven cannot resolve a classifier, stop and check the matching install or
configured repository; do not silently use an ordinary JAR.
Do not copy a full DLL/SO under the candidate's name.

## Keep Capability Selection Explicit

Use `-Dreactor.native.capabilities=http,redis` on every launch. This setting
does not choose a Maven artifact or classifier, or configure Redis. Keep Glowroot disabled.
Do not combine this profile with `shared-slab`, `outbound`, `trace-propagation`,
`jwt-security`, `public-edge` or `native-view` examples.

Checks run at build/startup, not for every request. Missing capabilities,
incorrect hashes or incompatible provenance stop startup. There is no silent
fallback to the full binary. REST and cache share the selected native runtime.

## Return To The Default

Build without `-Pnative-rest-redis` and launch the ordinary application. No Java
handler rewrite is needed. Verify your endpoint payloads, errors, RSS, RPS and
p99 with your normal Redis workload before choosing either package for production.
