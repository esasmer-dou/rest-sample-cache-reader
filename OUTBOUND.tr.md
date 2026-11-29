# Stok Servisini Çağırma ve Hesap API'lerini Koruma

[English](OUTBOUND.md) | [Turkish](OUTBOUND.tr.md)

Bu isteğe bağlı sample profilini kaynak koddan derleyin; uygulaması yayımlanmış
varsayılan `0.8.0` reader JAR'ında yoktur. Generated HTTP istemcisi, devre kesici
ve native HS256 filtresi kullanır. Yayımlanmış `4.9.0` native paketi zaten
`outbound-http` ve `edge-jwt` içerir; yalnız bu özellikler için native derleme
gerekmez. Normal Redis okuyucusu değişmez. `outbound`, `native-view` ve varsayılan
uygulama profillerini aynı derlemede birleştirmeyin.

## Hangi İşi Kim Yapar?

| İş | Sorumlu |
| --- | --- |
| Stok işlemi ve döndürülecek yanıt | Java |
| Üretilmiş istemci ve metot başına devre kararı | Java; dynamic proxy kullanılmaz |
| HTTP/1 bağlantısı ve bağlantıların tekrar kullanımı | Sunucudan ayrı Rust Tokio runtime'ı |
| Sonucu alma, çözme ve uygulamanın devam işlemi | Sınırlı Java tamamlama worker'ı |
| Geçersiz HS256 token'ını erken reddetme | İstenirse Rust; JNI kuyruğundan önce |
| Geçerli kimlik, rol ve iş yetkisi | Mevcut Java security starter'ı |

Bu derlemede Redis veya veritabanı çağrısı yoktur. Güncel ve eşleşen native
transport, HTTP/1 üzerinde HTTP ve doğrulanan HTTPS destekler. Proxy veya HTTP/2
için JDK decoder yolunu seçin. Aşağıdaki native yanıt aktarımı native transport
gerektirir; JDK decoder yoluna kendiliğinden geçmez.

## Eşleşen Bağımlılıklarla Derleyin

Eşleşen yayımlanmış `4.9.0` core, platform ve starter paketlerini Maven ile
çözümleyin, ardından sample profilini derleyin. Eşleşen native kütüphane zaten
`outbound-http,edge-jwt` içerir. Yalnız gerekli özellikleri içermeyen özel bir
artifact seçerseniz native derleme gerekir. [Native derleme rehberi](https://github.com/esasmer-dou/rust-java-rest/blob/master/platform/starter-http-client/NATIVE-INTEGRATION.tr.md)
gerekli artifact'leri açıklar.

```sh
mvn -Poutbound -DskipTests package
```

Sonuç `target-outbound` içine yazılır. Normal Redis okuyucusunun `target` dizini
değişmez. İstemciler ve başlangıç indeksi derleme sırasında üretilir. Bu örnekte
çalışma anında tarama veya reflection gerekmez.

## Yerel Stok Servisini Başlatın

Bu repository içinde bir terminal açın. Örnek Linux içindir. Windows'ta aynı
özellikleri ortam değişkenleriyle verin ve eşleşen DLL'nin mutlak yolunu kullanın.

```sh
SAMPLE_API_ENABLED=false SAMPLE_OUTBOUND_ENABLED=false \
SAMPLE_BACKEND_ENABLED=true REACTOR_SECURITY_ENABLED=false SERVER_PORT=8082 \
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

Aynı ana sınıf bu ayarlarla yalnız `StockBackend` bileşenini başlatır.
Kullanılmayan istemciler oluşturulmaz. Servis küçük/büyük JSON, ikili veri ve
bilerek HTTP 500 döndüren bir hata adresi sunar.

## REST Uygulamasını Başlatın

Başka bir terminal kullanın. Aşağıdaki anahtar **yalnız yerel deneme içindir**.
Gerçek ortamda güçlü bir anahtarı deployment Secret üzerinden verin.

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

İlk hata çağrısı stok servisine ulaşır. Hemen yaptığınız ikinci çağrı, ilgili
metodun devresi açıkken 503 alır. Small ve heavy metotlarının devreleri ayrıdır.
Örnekte kısa bir toparlanma süresi vardır. Gerçek servisiniz için uygun süreyi
seçin.

Mevcut decoder rotaları `CompletionStage<RawResponse>` döndürür. JNI worker socket
sonucunu beklemez. Yanıt yine Java `byte[]` ve `RawResponse` nesnelerine dönüşür.
Ayrı native aktarım rotalarını açmak bu davranışı değiştirmez.

## Native Gövde Aktarımını Açın

K-001: JNI. Güncel core, HTTP starter ve full native artifact aynı kaynak revizyonundan
olmalı; native response completion desteği bulunmalı. Eski binary'de yalnız
`outbound-http` bulunması yeterli değildir. Dar REST+Redis adayı bu örneği desteklemez.
Yeni feature birleşimi veya FFM yolu gerekmez.

`sample.outbound.native-response.enabled` varsayılan olarak `false` değerindedir.
Aktarım rotaları yalnız bu `outbound` profilinde, açıkça etkinleştirilince oluşur.
Yukarıdaki upstream ve base URL ayarını koruyup uygulamayı yeniden başlatın:

```sh
SAMPLE_OUTBOUND_NATIVE_RESPONSE_ENABLED=true \
REACTOR_HTTP_CLIENT_TRANSPORT=rust-native \
REACTOR_HTTP_CLIENT_MAX_RESPONSE_BYTES=262144 \
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

| Aktarım rotası | Yerel upstream örneği |
| --- | --- |
| `/api/v1/stock/native/small` | Küçük JSON |
| `/api/v1/stock/native/large` | 128 KiB açıklama içeren JSON |
| `/api/v1/stock/native/binary` | NUL ve UTF-8 olmayan değerler içeren ikili veri |
| `/api/v1/stock/native/error` | Özgün gövdesiyle HTTP 500 |

Handler doğrudan `PreparedRequest.request().executeNativeResponse()` döndürür.
`getBody()` çağırmayın, gövdeyi decode/encode etmeyin ve döndürmeden önce yanıtı
kapatmayın: sahipliği REST completion devralır. Status, content type ve uçtan uca
header'lar korunur. Bu sabit GET çağrılarının zaman aşımı 2 saniyedir; retry ve
otomatik devre kesici yoktur. `/api/v1/stock/error` mevcut devre kesicisini korur.
Yanlış transport, kapalı outbound, kapalı native TLS seçimi veya 256 KiB altındaki
yanıt limiti REST uygulaması başlamadan hata verir. TLS güven ve hostname
doğrulaması transport katmanında kalır.

Upstream status iki native handle-completion capability'sinde de korunur.
Capability 1, status `0` "sahipliği devralınan native yanıtın status'unu koru"
anlamına geldiğinde mevcut encoded-frame fallback yolunu kullanır. Capability 2
bu değeri doğrudan handle yolunda destekler; bu bir iç optimizasyondur. Public
sözleşme veya yayımlanmış ABI sürümü değişmez; REST JNI ABI `29` kalır.
Capability-1 kütüphaneyle de eşleşen güncel Java completion bridge'i kullanın.

İlk 2026-11-01 EmaTech koşusu capability-1 fallback yolunu gerçek HTTP ile doğruladı:
küçük/büyük/ikili gövde, header ve upstream HTTP 500; ayrıca legacy decoder ve
opt-in kapalı davranışı. Core 59, sample contract 4 ve live 1 test geçti; skip yok.
Sonraki v13 capability-2 kabulünde gerçek P02/P03 HTTP ve threshold kontrollerini
içeren 69 seçili test geçti; skip yok. Güncel `CacheResponsesTest` ayrı çalıştı:
9 test geçti, skip yok. REST JNI ABI `29` kalır; bu sonuçlar RSS/throughput kabulü
değildir.

## Outbound Runtime'ını Tekrar Kullanın

`NativeStockHandler` ve generated decoder istemcisi aynı yönetilen
`ReactorHttpClientRuntime` nesnesini kullanır. Sabit metadata bir kez hazırlanır;
yanıt saklanmaz. Handler içinde `fromProperties()` çağırmayın ve runtime'ı
kapatmayın; yaşam döngüsünü uygulama kapanışı yönetir. Güncel Rust outbound
executor'ı, worker sayısı eşleşen native istemciler arasında da paylaşılır.
Hyper ve agent executor'ları birleştirilmez. Ayrı native istemcilerin bağlantı/TLS
durumu ve bütçeleri ayrıdır; ayrı Java runtime'larının completion worker'ları
yine ayrıdır. Enjekte edilen runtime üzerinde yeni mantıksal istemci oluşturmak
yeni runtime/thread kümesi oluşturmaz.

v13 EmaTech native socket suite'i 32 testle geçti; skip yok. Buna
`NativeHttpTransportTest#slowClientDoesNotBlockOtherClientOnSharedIoExecutor`
dahildir. İki client eşleşen tek-worker outbound executor kullanır; completion
worker'ları ayrıdır. Yavaş origin sınırlı bir latch arkasında tutulurken hızlı
origin'e dört çağrı tamamlanır. Yavaş client kapatılınca bekleyen çağrısı sonlanır;
hızlı client'ın decoded ve owned-native yanıtları çalışmaya devam eder. Bu,
outbound API 1 ilerleme/kapanış izolasyonu testidir; inbound capability-2
completion yolunun testi değildir. Watchdog bir gecikme hedefi değildir; kesin
scheduling fairness, RSS ve throughput kabulü ayrı kalır. Bu koşuda v13 kullanıldı,
sonraki v14 adayı doğrulanmış sayılmaz.

Eşleşen workspace bağımlılıklarıyla uzak kabul ortamında seri çalıştırın:

```sh
mvn -Poutbound -Dtest=NativeStockHandlerContractTest test
mvn -Poutbound -Dtest=NativeResponseForwardingLiveTest \
  -Dreactor.test.outbound-native-response=true \
  -Drust.lib.path=/opt/native/librust_hyper.so test
```

İlk suite JNI kullanmaz. İkincisi yerel fixture ile decoder-only/native-enabled
uygulamaları sırayla başlatır; küçük/büyük/ikili/hatalı yanıtları karşılaştırır ve
decoder rotasını da çağırır. Tek başına JUnit console kullanılırsa
`reactor.test.child-classpath` tam outbound sınıf/resource ve bağımlılık classpath'i
olmalıdır. Bunlar sözleşme kontrolleridir; RSS/throughput kabulü değildir.

## Geçersiz Token'ı Rust'ta Reddedin

REST uygulamasını başlatmadan önce `SAMPLE_EDGE_JWT_ENABLED=true` verin.
Başlangıç kodu, rotalardan önce üretilmiş `AuthHandler_EdgeJwtPolicies` sınıfını
kurar. Bu ayar verilmezse kimlik doğrulama Java'da kalır.

```sh
export SAMPLE_EDGE_JWT_ENABLED=true
mvn -Poutbound -Drust.lib.path=/opt/native/librust_hyper.so exec:java
```

Üçüncü terminalde aynı deneme anahtarıyla bir token üretin:

```sh
export REACTOR_SECURITY_JWT_HMAC_SECRET='test-only-012345678901234567890123456789'
TOKEN=$(mvn -q -Poutbound exec:java \
  -Dexec.mainClass=com.reactor.sample.outbound.TokenTool -Dexec.args=valid)
curl -i -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8080/api/v1/account/me
curl -i -H "Authorization: Bearer $TOKEN" http://127.0.0.1:8080/api/v1/account/admin
curl -i -H 'Authorization: Bearer invalid' http://127.0.0.1:8080/api/v1/account/me
```

Geçerli reader token'ı `/me` için 200, `/admin` için 403 alır. Geçersiz token,
Java'ya ulaşmadan 401 alır. `TokenTool expired` süresi geçmiş imzalı token üretir.
`TokenTool admin` yönetici token'ı üretir. Bu araç kimlik sunucusu değildir.
Geçerli kimliği ve rolü Java doğrulamaya devam eder. Daha hızlı sonuç almak için
korumalı bir rotayı herkese açık edge cache rotasına çevirmeyin.

Üretilmiş installer kullanıldığında yerleşik HS256 guard, Rust'ın o isteğe ait
kanıtını kullanır. Aynı imza iki kez doğrulanmaz. Java, guard çalıştığı andaki
süreyi, kimliği ve rolü kontrol eder. Farklı ayarlar başlangıçta hata verir.
Sahte HTTP başlıkları kanıt yerine geçmez. `/api/v1/account/async-me` aynı guard'ı
`CompletionStage<RawResponse>` rotasında gösterir. Kanıt, sonraki uygulama
callback'lerine taşınmaz. Özel Java verifier'ın mevcut kontrolleri korunur.

Özel metrics endpoint'inde şu sayaçlar vardır:
`reactor_native_edge_jwt_signature_checks_total`,
`reactor_native_edge_jwt_proof_accepted_total` ve
`reactor_native_edge_jwt_proof_rejected_total`.
Generated guard native kanıtı kabul edince sayaç artar. Sonraki rol kontrolü 403
döndürebilir. Bu sayaç yetki kontrolünün başarılı olduğunu göstermez.
Sınırlı özet cache'i kullanıldığı için imza kontrol sayısı istek sayısına eşit
olmak zorunda değildir. Beklenmeyen kanıt reddini inceleyin.
Sayaçlar kullanıcı veya token bilgisi içermez.

## Yanıt Gövdesi Nasıl Taşınır?

Decoder yolu, her çağrı için tek bir gövde dizisi döndürür. Tamamlama bilgisi ayrı
taşınır. Java, gövdeyi ikinci bir yanıt dizisinden çıkarıp yeniden kopyalamaz.
Mevcut `byte[]`, String ve DTO decoder kullanımı değişmez. Aynı kaynak setine ait
native binary'yi kullanın. Gerekli split-completion sembolü başlangıçta denetlenir.

Örnekteki `ProtectedStockClient.small()` ve `heavy()` metotları yalnız gövde
döndürür. Native istemci bu yolda ek `HttpClientResponse` nesnesi ve gövdeyi
ayıran future üretmez. Kullanılmayan yanıt başlıklarını da Java nesnelerine
çevirmez. HTTP başlık ve boyut kontrolleri çalışmaya devam eder.

Status veya yanıt başlıklarına ihtiyacınız varsa istemci dönüşünü
`CompletionStage<HttpClientResponse<byte[]>>` olarak tanımlayın. Bu yolda
başlıklar korunur. İki kullanım da çağrıya ait bağımsız `byte[]` döndürür;
iş mantığınız Java'da kalır. Gövdenin JNI üzerinden kopyalanması tamamen kalkmaz.

Tamamlama worker'ı başlangıçta park eder. Bir yanıt sonrasındaki kısa boşlukta
mevcut native beklemeyi kullanır; sonraki yanıt geldiğinde hemen uyanır. Gerçekten
boşta kalınca yeniden süresiz park eder. Her isteğe sabit gecikme, yeni timer
veya thread eklenmez. Bunun için ek bir property vermeniz gerekmez.

Small ve heavy örneklerinin parametreleri yoktur. Üretilmiş native istemci,
sabit URI ve başlık tanımını başlangıçta bir kez hazırlar. Bu hazırlık normal
`StockClient` için de devre kesicili `ProtectedStockClient` için de geçerlidir.
Yanıt tutulmaz; her çağrı stok servisine gider. Parametre veya çağrıya özel başlık
sağlayıcısı olan metotlar dinamik hazırlığı kullanır. Aynı `traceparent` veya
kullanıcı başlığı farklı çağrılara kopyalanmaz. Yeni annotation/property gerekmez.

## Path Parametrelerini Deneyin

İzole örnekte senkron ve asenkron path kullanımı da bulunur:

```sh
curl 'http://127.0.0.1:8080/api/v1/account/path/alpha/beta'
curl 'http://127.0.0.1:8080/api/v1/account/async-path/%C4%B0zmir/%C3%87a%C4%9Fr%C4%B1'
```

İlk çağrı `alpha|beta`, ikinci çağrı UTF-8 metin olarak `İzmir|Çağrı` döndürür.
İkisi de normal `@PathVariable` parametrelerini kullanır. Asenkron metot
`CompletionStage<RawResponse>` döndürür. JNI kuyruğu sekiz parametre çifti için
yer ayırmak yerine hazırlanmış path metnini taşır. Parametresiz işte boş string
kullanılır; path buffer'ı ayrılmaz. Uygulamada ek ayar yapmanız gerekmez.

## İhtiyacınıza Göre Ayar Seçin

| İhtiyaç | Tam ayar ve etkisi |
| --- | --- |
| Devre kesici olmadan native HTTP | `sample.outbound.breaker.enabled=false`; yalnız `StockClient` oluşturulur |
| Bağımlılık hatasını sınırlamak | `sample.outbound.breaker.enabled=true`; yalnız `ProtectedStockClient` oluşturulur |
| HTTPS servisini çağırmak | Güncel eşleşen native TLS transport veya decoder rotaları için `reactor.http-client.transport=jdk` |
| Geçersiz HS256 trafiğini erken kesmek | `sample.edge.jwt.enabled=true`; eşleşen native özellik ve Java güvenliği gerekir |
| Native sayaçları yerelde görmek | `sample.diagnostics.enabled=true`; `/api/v1/account/metrics` açılır; dışarıya açmayın |

Örnek varsayılanlarının tamamı `src/outbound/resources/rust-spring.properties`
dosyasındadır. Başlangıç seçimi `micro-rest`, dokuz mantıksal çağrı slotu,
sekiz bağlantı ve bir tamamlama worker'ıdır. Bir slot, henüz devam işlemi bitmemiş
tamamlama için pay bırakır. Kaynaklar bu işlem bitmeden serbest bırakılamaz.
Stok rotası aynı anda sekiz işlem
kabul eder. Kabul sırasını en fazla 125 ms bekler. Aşırı yükte 503 dönmesi bu
yüzden normaldir. Kuyruğu büyütmek, stok servisinin kapasitesini artırmaz.

Ölçülmüş c256 ani yük reçetesinde
`reactor.rust.jni.queue-capacity=512` bütün transport kollarına eşit verilir.
Bir JNI worker, bir CPU ve 128 MiB uygulama sınırı korunur. Normal `micro-rest`
varsayılanı 128 kalır. Bu reçeteyi seçmeden önce p99 ve RSS ölçün. Yalnız hatayı
gizlemek için kopyalamayın. Çağrı zaman aşımını ve sınırlı yanıt boyutunu koruyun.

Kapasite karşılaştırması ayrıca iki transport için eşit olarak
`reactor.rust.route-budget.stock.route-admission.queue-timeout-ms=1000` kullanır.
Bu ayar, örnekteki 125 ms hızlı ret varsayılanından ayrıdır. Ani yükü sırada
bekletir; p99'un 125 ms altında kalacağını garanti etmez.

Native 3 MiB byte bütçesi, transport rezervasyonunu sınırlar. Container'ın toplam
RSS sınırı değildir. [HTTP istemci rehberi](https://github.com/esasmer-dou/rust-java-rest/blob/master/platform/starter-http-client/README.tr.md)
ve [HS256 rehberi](https://github.com/esasmer-dou/rust-java-rest/blob/master/NATIVE_JWT.tr.md)
iptali, sınırları ve desteklenmeyen özellikleri açıklar.
