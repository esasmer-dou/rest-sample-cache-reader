# İsteğe Bağlı REST + Redis Native Paketi

[English](NATIVE_REST_REDIS.md) | [Türkçe](NATIVE_REST_REDIS.tr.md)

Bu aday, yalnız HTTP sunan ve Redis okuyan servisler içindir. Java handler'ları,
projection ayarları ve Redis bağlantı ayarları değişmez. Normal tam paket
varsayılan olarak kalır.

## Paketi Seçin

| Servisin ihtiyacı | Paket |
| --- | --- |
| Yalnız HTTP ve Redis | Açıkça seçilen `rest-redis` adayı |
| Dubbo, Glowroot, WebSocket, JWT, edge cache, dış HTTP veya shared slab | Normal tam paket |

Aday, kullanılmayan native özellikleri içermez. Her yanıtı önbelleğe almaz.
Veriyi veya Java iş mantığını değiştirmez. Native dosyanın küçülmesi, işlem
RSS'inin aynı miktarda azalacağı anlamına gelmez.

## Doğrulanmış Kanıt ve Sınırlar

16 Kasım 2026 tarihli temiz Native Build CI çalışması `43840542141`,
`0fa06147cdf488025f2be320f2714ecdca5bf04d` revision'ında dört çapraz derlemeyi
`compile_only=true` ile geçti: Linux x64, Linux ARM64, Windows x64 ve macOS ARM64. Yalnız derleme
(compile-only) kanıtı olan `rest-redis-distribution`, `rest/native` ve
`cache/native` dizinlerini sağlar. Linux adaylarında GLIBC alt sınırı `2.17` kalır.

Gerçek Maven classifier kapısı, çözümlenen REST ve cache aday JAR'larının
ikisinde de dört platform paket provenance kontrolüyle geçti. Runtime kanıtı
yalnız Linux x64 içindir; metadata `runtime.verified=false` olarak kalır.
Windows/ARM64 runtime kabulü, yayımlanmış release veya yeni sürüm iddiası yoktur.
Linux x64 sample/Redis A/B testi üç çiftle tamamlandı. Yük RSS'i 5,46-10,23 MiB
azaldı. Tüm bellek ve p99 sınırları geçti. Ancak 12 RPS karşılaştırmasının 6'sı
0,98x alt sınırını geçemedi. Toplam performans kabulü açık kaldı. Normal tam
paket varsayılan kalır. Adayı seçmeden önce kendi rotalarınız ve CPU sınırlarınızla
aynı kontrolleri uygulayın.

## Eşleşen Aday JAR'larla Derleyin

Kaynak sürümleri, sample'ın platform parent'ıyla eşleşen REST `4.8.2` ve cache
`0.9.2`'dir. Bunlar yeni yayımlanmış sürüm duyurusu değildir. Normal kaynak
derlemesindeki gibi eşleşen parent, BOM, starter, Maven plugin ve codegen
artifact'leri erişilebilir olmalıdır.

Doğrulanmış CI `rest-redis-distribution` içeriğini, üç checkout'u barındıran
çalışma alanında `artifacts/native-rest-redis` altına yerleştirin.
`distribution.json`, kök provenance ve platform sidecar dosyalarını koruyun.
Üretici komutlarını sample dizininden değil, bu çalışma alanından çalıştırın:

```powershell
$distribution = (Resolve-Path "artifacts/native-rest-redis").Path
mvn -B -ntp -f rust-java-rest/pom.xml -Pnative-rest-redis -DskipTests "-Dreactor.native.rest-redis.dir=$distribution/rest/native" clean install
mvn -B -ntp -f java-rust-cache/pom.xml -Pnative-rest-redis -DskipTests "-Dreactor.native.rest-redis.dir=$distribution/cache/native" clean install
```

Her üretici profili `rest-redis` JAR'ını ek artifact olarak üretir ve paketleme
sırasında aday sözleşmesini doğrular. `install`, iki classifier'ı o makinenin
yerel Maven deposuna sağlar; uzak depoda yayımlamaz. Full native kaynakları
ayrı kalır. `-DskipTests`, runtime veya performans kanıtı değildir.

Sample'ın `native-rest-redis` profili aşağıdaki bağımlılık seçimini zaten uygular.
Mevcut starter bağımlılığını düzenler; profil kullanırken ikinci bir starter veya
bu bağımlılıkların kopyalarını eklemeyin:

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

Doğrudan normal runtime bağımlılıklarını kaldırın; classifier'sız veya
`core-runtime` full JAR'larına giden diğer transitif yolları da dışlayın.
Parent'tan gelen compiler ayarını koruyun: REST ve cache `codegen` classifier'ları
yalnız `annotationProcessorPaths` üzerinde kalır, runtime classpath'e eklenmez.
Bunları `rest-redis` ile değiştirmeyin.

Aday JAR'larını install ettikten sonra bu sample'ın kök dizininde çalıştırın:

```sh
mvn -B -ntp -Pnative-rest-redis clean verify
mvn -B -ntp -Pnative-rest-redis dependency:tree -Dincludes=com.reactor:rust-java-rest,com.reactor:java-rust-cache
mvn -B -ntp -Pnative-rest-redis exec:java -Dreactor.native.capabilities=http,redis
```

Ayrı çıktı dizini `target-rest-redis` olur. Bağımlılık listesinde iki kütüphane de
`rest-redis` classifier'ı ile görünmelidir. Normal JAR'ları aynı listeye eklemeyin.
Maven classifier'ı bulamazsa eşleşen install işlemini veya ayarlı depoyu
kontrol edin; sessizce normal JAR'a dönmeyin. Tam DLL/SO dosyasını adayın adıyla
kopyalamayın.

## Yetenekleri Açıkça Belirtin

Her başlangıçta `-Dreactor.native.capabilities=http,redis` kullanın. Bu özellik
Maven artifact'ini veya classifier'ını seçmez ve Redis bağlantısını ayarlamaz.
Glowroot kapalı kalmalıdır.
Bu profili `shared-slab`, `outbound`, `trace-propagation`, `jwt-security`,
`public-edge` veya `native-view` örnekleriyle birlikte seçmeyin.

Kontroller derleme ve başlangıç sırasında çalışır. Her istekte tekrarlanmaz.
Eksik yetenek, yanlış hash veya uyumsuz kaynak kaydı varsa başlangıç durur.
Sistem sessizce tam dosyaya geçmez. REST ve cache, seçilen native runtime'ı
ortak kullanır.

## Varsayılana Dönün

`-Pnative-rest-redis` olmadan derleyip normal uygulamayı başlatın. Java
handler'larını değiştirmeniz gerekmez. Üretim için seçim yapmadan önce kendi
Redis iş yükünüzle yanıtları, hataları, RSS, RPS ve p99 değerlerini doğrulayın.
