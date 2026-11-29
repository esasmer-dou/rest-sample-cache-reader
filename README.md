# rest-sample-cache-reader

[English](README.md) | [Türkçe](README.tr.md)

[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](#requirements)
[![Platform 4.10.1](https://img.shields.io/badge/rust--java--rest-4.10.1-blue.svg)](https://github.com/esasmer-dou/rust-java-rest)
[![Release 0.9.0](https://img.shields.io/badge/release-0.9.0-green.svg)](CHANGELOG.md)

Reference **read-only Rust-Java REST** service serving pre-materialized nested JSON from Redis over Rust JNI (`rust-java-rest:4.10.1` + `java-rust-cache:0.10.0`). Also hosts the **full 4-sample Docker Compose stack** (`postgres` + `redis` + `cache-writer` + `cache-reader` + `dubbo-provider` + `dubbo-consumer`).

```text
HTTP Client ─► Rust Hyper Edge ─► JNI ─► CustomerCacheHandler ─► Optional L1 / Rust Redis JNI ─► Redis
```

---

## Requirements

- **Java 21** · **Maven 3.9+**
- **Redis 7** (populated by [rest-sample-cache-writer](https://github.com/esasmer-dou/rest-sample-cache-writer))
- Optional: **Docker** to run the full 4-sample stack locally

---

## Quick Start

### Option A — Run the Full 4-Sample Stack with Docker Compose

From `rest-sample-cache-reader/docker/compose` (with sibling sample repos checked out in the parent directory):

```bash
cd docker/compose
docker compose up --build --wait --wait-timeout 180
```

Once healthy:
- **Cache Reader:** `http://127.0.0.1:18081`
- **Dubbo Consumer:** `http://127.0.0.1:18082`

### Option B — Run Standalone Against Local Redis

```bash
mvn clean package
mvn exec:java
```

Verify with `curl` (replace `8080` with `18081` if using Docker Compose):

```bash
curl -s http://127.0.0.1:8080/api/v1/cache/customers/meta
curl -s http://127.0.0.1:8080/api/v1/cache/customers/1
curl -s "http://127.0.0.1:8080/api/v1/cache/customers/by-customer-no?customerNo=CUST-1001"
curl -s http://127.0.0.1:8080/api/v1/cache/customers/segments/ENTERPRISE
curl -s http://127.0.0.1:8080/api/v1/cache/customers/statuses/ACTIVE
curl -s http://127.0.0.1:8080/api/v1/cache/customers/campaigns/SPRING-2026/candidates
curl -s http://127.0.0.1:8080/api/v1/cache/customers/cache-metrics
```

---

## Endpoints

| Method & Path | Description |
|---|---|
| `GET /api/v1/cache/customers/{id}` | Customer detail JSON by numeric ID |
| `GET /api/v1/cache/customers/by-customer-no?customerNo=...` | Customer detail JSON by customer number |
| `GET /api/v1/cache/customers/segments/{segment}` | Customers in a segment |
| `GET /api/v1/cache/customers/statuses/{status}` | Customers by status |
| `GET /api/v1/cache/customers/campaigns/{campaign}/candidates` | Campaign candidate list |
| `GET /api/v1/cache/customers/meta` | Active snapshot version & metadata |
| `GET /api/v1/cache/customers/cache-metrics` | Native Redis & L1 cache metrics |

---

## Optional Feature Profiles & Guides

| Maven Profile | Guide | What It Demonstrates |
|---|---|---|
| `-Pnative-rest-redis` | [NATIVE_REST_REDIS.md](NATIVE_REST_REDIS.md) | Direct Rust HTTP-to-Redis read path (zero JNI per hit) |
| `-Pshared-slab` | [SHARED_SLAB.md](SHARED_SLAB.md) | Native off-heap shared slab cache |
| `-Pjwt-security` | [JWT_SECURITY.md](JWT_SECURITY.md) | Edge JWT verification before Java dispatch |
| `-Poutbound` | [OUTBOUND.md](OUTBOUND.md) | Native Rust outbound HTTP client calls |
| `-Pnative-view` | [NATIVE_VIEW.md](NATIVE_VIEW.md) | Typed native read-only views |
| `-Ptrace-propagation` | [TRACE_PROPAGATION.md](TRACE_PROPAGATION.md) | W3C `traceparent` propagation across JNI |
| `-Ppublic-edge` | [docs/public-edge.md](docs/public-edge.md) | Hardened public edge configuration |

---

## Tuning Guide

Defaults live in [rust-spring.properties](src/main/resources/rust-spring.properties) (`reactor.runtime.profile=micro-rest`, `access-mode=read-only`).

### Production Standalone + Versioned L1 Cache

```properties
reactor.runtime.profile=micro-rest
reactor.cache.redis.topology=standalone
reactor.cache.redis.access-mode=read-only
reactor.cache.redis.host=redis.internal
reactor.cache.redis.port=6379
reactor.cache.redis.read-connections=4
reactor.cache.redis.write-connections=0

# Route concurrency budgets (point reads get a wider lane than list scans)
reactor.rust.route-workload.cache-read.route-admission.max-concurrent=64
reactor.rust.route-budget.cache-read-point.route-admission.max-concurrent=128

# Optional in-process L1 versioned cache (see config/l1.properties)
sample.cache.customer.version-cache-ms=1000
reactor.cache.l1.enabled=true
reactor.cache.l1.max-bytes=16777216
```

Ready-made overlays:
- [production.properties](src/main/resources/config/production.properties) — production timeouts & route limits
- [l1.properties](src/main/resources/config/l1.properties) — versioned L1 cache tuning
- [advanced-tuning.properties](src/main/resources/config/advanced-tuning.properties) — connection pool & payload limits

---

## Further Reading

- [Functional Operations](docs/functional-operations.md) · [Docker Compose Stack](docker/compose/docker-compose.yml) · [Changelog](CHANGELOG.md)
