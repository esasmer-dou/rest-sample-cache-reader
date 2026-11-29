# Changelog

## 0.9.0 - 2026-11-29

Aligned with REST/platform `4.10.1`, cache `0.10.0`, plain Dubbo `0.10.0` and Spring Dubbo `0.9.2`. Includes the outbound sample's native response forwarding
(`NativeStockHandler`, opt-in through `sample.outbound.native-response.enabled`) and
the deferred native cache HTTP path (`sample.cache.customer.native-deferred-http-enabled`).
The deferred path stays off: in a paired measurement it was slower than the default
path, so it remains an explicit opt-in. Cache native snapshot transfer and selective
request metadata are now on by default through the libraries.

## Unreleased

Use cache `0.9.3` with REST/platform `4.9.0`. Redis keys, endpoints and runtime settings are unchanged.

[Upgrade notes](docs/CACHE_0.9.3.md) | [Türkçe geçiş notları](docs/CACHE_0.9.3.tr.md)

## 0.8.3 - 2026-11-23

Aligned with REST/platform `4.9.0`.

[Release notes](docs/RELEASE_NOTES_v0.8.3.md) | [Türkçe sürüm notları](docs/RELEASE_NOTES_v0.8.3.tr.md)

## 0.8.1 - 2026-10-30

Align REST/platform `4.8.1`, cache `0.9.1` and shared model `0.5.1`. Include the corrected ARM64 provenance sidecars and documentation corrections; native binary bytes and ABI contracts are unchanged.

REST/platform `4.8.1`, cache `0.9.1` ve ortak model `0.5.1` ile hizalanır. Düzeltilen ARM64 provenance yan dosyalarını ve belge düzeltmelerini içerir; native binary baytları ve ABI sözleşmeleri değişmez.

Model/utility `0.5.1`; agent `0.7.1` unchanged / değişmez.
Historical versions remain unchanged / Tarihsel sürümler değiştirilmez.
No ARM hardware qualification or F18 closure / ARM donanım doğrulaması veya F18 kapanışı iddiası yoktur.

[English release notes](docs/RELEASE_NOTES_v0.8.1.md) | [Türkçe sürüm notları](docs/RELEASE_NOTES_v0.8.1.tr.md)
