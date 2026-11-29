# rest-sample-cache-reader

[English](README.md) | [Türkçe](README.tr.md)

[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](#gereksinimler)
[![Platform 4.10.1](https://img.shields.io/badge/rust--java--rest-4.10.1-blue.svg)](https://github.com/esasmer-dou/rust-java-rest)
[![Sürüm 0.9.0](https://img.shields.io/badge/release-0.9.0-green.svg)](CHANGELOG.md)

Önceden hazırlanmış iç içe JSON dokümanlarını Redis'ten Rust JNI üzerinden sunan salt okunur referans **Rust-Java REST** servisi (`rust-java-rest:4.10.1` + `java-rust-cache:0.10.0`). Aynı zamanda **4 örnek uygulamanın tam Docker Compose yığınını** (`postgres` + `redis` + `cache-writer` + `cache-reader` + `dubbo-provider` + `dubbo-consumer`) barındırır.

```text
HTTP İstemci ─► Rust Hyper Edge ─► JNI ─► CustomerCacheHandler ─► Opsiyonel L1 / Rust Redis JNI ─► Redis
```

---

## Gereksinimler

- **Java 21** · **Maven 3.9+**
- **Redis 7** ([rest-sample-cache-writer](https://github.com/esasmer-dou/rest-sample-cache-writer) tarafından doldurulur)
- İsteğe bağlı: Tam 4 servisli yığını yerelde çalıştırmak için **Docker**

---

## Hızlı Başlangıç

### Seçenek A — 4 Örnek Uygulamayı Docker Compose ile Tek Komutta Çalıştırın

`rest-sample-cache-reader/docker/compose` dizininde (diğer örnek repolar üst dizinde yan yana iken):

```bash
cd docker/compose
docker compose up --build --wait --wait-timeout 180
```

Servisler hazır olduğunda:
- **Cache Reader:** `http://127.0.0.1:18081`
- **Dubbo Consumer:** `http://127.0.0.1:18082`

### Seçenek B — Yerel Redis'e Karşı Tek Başına Çalıştırın

```bash
mvn clean package
mvn exec:java
```

`curl` ile doğrulayın (Docker Compose kullanıyorsanız `8080` yerine `18081` yazın):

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

## Uç Noktalar

| Metot ve Yol | Açıklama |
|---|---|
| `GET /api/v1/cache/customers/{id}` | Sayısal ID ile müşteri detay JSON'u |
| `GET /api/v1/cache/customers/by-customer-no?customerNo=...` | Müşteri numarasıyla detay JSON'u |
| `GET /api/v1/cache/customers/segments/{segment}` | Belirli segmentteki müşteriler |
| `GET /api/v1/cache/customers/statuses/{status}` | Belirli durumdaki müşteriler |
| `GET /api/v1/cache/customers/campaigns/{campaign}/candidates` | Kampanya aday listesi |
| `GET /api/v1/cache/customers/meta` | Aktif snapshot sürümü ve üst verisi |
| `GET /api/v1/cache/customers/cache-metrics` | Native Redis ve L1 önbellek metrikleri |

---

## İsteğe Bağlı Özellik Profilleri ve Rehberler

| Maven Profili | Rehber | Gösterdiği Özellik |
|---|---|---|
| `-Pnative-rest-redis` | [NATIVE_REST_REDIS.tr.md](NATIVE_REST_REDIS.tr.md) | Doğrudan Rust HTTP → Redis okuma yolu (hit başına JNI yok) |
| `-Pshared-slab` | [SHARED_SLAB.tr.md](SHARED_SLAB.tr.md) | Native off-heap paylaşımlı slab önbellek |
| `-Pjwt-security` | [JWT_SECURITY.tr.md](JWT_SECURITY.tr.md) | Java öncesi edge JWT doğrulaması |
| `-Poutbound` | [OUTBOUND.tr.md](OUTBOUND.tr.md) | Native Rust giden HTTP istemcisi |
| `-Pnative-view` | [NATIVE_VIEW.tr.md](NATIVE_VIEW.tr.md) | Tipli native salt okunur görünümler |
| `-Ptrace-propagation` | [TRACE_PROPAGATION.tr.md](TRACE_PROPAGATION.tr.md) | JNI üzerinden W3C `traceparent` aktarımı |
| `-Ppublic-edge` | [docs/public-edge.tr.md](docs/public-edge.tr.md) | Sertleştirilmiş halka açık edge yapılandırması |

---

## Tuning Rehberi

Varsayılan ayarlar [rust-spring.properties](src/main/resources/rust-spring.properties) içindedir (`reactor.runtime.profile=micro-rest`, `access-mode=read-only`).

### Üretim Standalone + Sürümlü L1 Önbellek

```properties
reactor.runtime.profile=micro-rest
reactor.cache.redis.topology=standalone
reactor.cache.redis.access-mode=read-only
reactor.cache.redis.host=redis.internal
reactor.cache.redis.port=6379
reactor.cache.redis.read-connections=4
reactor.cache.redis.write-connections=0

# Rota eşzamanlılık bütçeleri (nokta okumalar liste taramalarından daha geniş şerit alır)
reactor.rust.route-workload.cache-read.route-admission.max-concurrent=64
reactor.rust.route-budget.cache-read-point.route-admission.max-concurrent=128

# İsteğe bağlı bellek içi sürümlü L1 önbellek (bkz. config/l1.properties)
sample.cache.customer.version-cache-ms=1000
reactor.cache.l1.enabled=true
reactor.cache.l1.max-bytes=16777216
```

Hazır katman dosyaları:
- [production.properties](src/main/resources/config/production.properties) — üretim zaman aşımları ve rota sınırları
- [l1.properties](src/main/resources/config/l1.properties) — sürümlü L1 önbellek ayarları
- [advanced-tuning.properties](src/main/resources/config/advanced-tuning.properties) — bağlantı havuzu ve payload sınırları

---

## İlgili Rehberler

- [Fonksiyonel Operasyonlar](docs/functional-operations.tr.md) · [Kullanıcı Rehberi](docs/USER_GUIDE.tr.md) · [Docker Compose Yığını](docker/compose/docker-compose.yml) · [Değişiklik Günlüğü](CHANGELOG.md)
