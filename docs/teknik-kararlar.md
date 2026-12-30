# Teknik kararlar

## Veri modeli
- **İlişkiler:** ayrıntı [veri-modeli.md](veri-modeli.md). `@OneToOne` (yorum → sipariş) bilerek tek yönlüdür: ters
  taraf LAZY çalışmaz ve listelerde N+1 üretir.
- **Cascade:** yalnız sipariş → kalem (`ALL` + `orphanRemoval`). Diğer kayıtların kendi yaşam döngüsü vardır; bir
  cascade silme mali geçmişi veya ortak tanımları yok edebilirdi.
- **Yükleme:** ilişkiler LAZY; her kullanım için gerekenler JPQL `JOIN FETCH` ile istenir. `open-in-view=false`,
  yanıtlar DTO.
- **Eşzamanlılık:** sipariş/ödemede satır kilidi (`PESSIMISTIC_WRITE`, sabit sırada: masa → sipariş → ürünler →
  adisyon; 5 sn bekleme), ürün vb. için `@Version`, çift tıklamaya karşı `Idempotency-Key` + UNIQUE.
- **Şema:** `ddl-auto=update`; gerekçe ve riskleri [isletim.md](isletim.md#prodda-ddl-autoupdate-kararı).

## Güvenlik
- **CORS:** kökenler `CORS_ALLOWED_ORIGINS` (varsayılan `http://localhost:3000,http://localhost:5173`); metotlar
  GET, POST, PUT, PATCH, DELETE, OPTIONS; başlıklar `Authorization`, `Content-Type`, `Idempotency-Key`,
  `X-Request-Id`; açığa verilen `X-Request-Id`, `Location`; `allowCredentials=false`. Ön kontrol token istemez.
- **CSRF neden kapalı:** oturum ve çerez yok (`STATELESS`); kimlik yalnız istemcinin kendisinin eklediği
  `Authorization: Bearer` başlığından okunur. Tarayıcı bu başlığı başka siteden gelen isteğe kendiliğinden eklemez.
  **Açılması gereken durum:** token çereze konursa veya HTTP Basic/oturum gibi tarayıcının otomatik gönderdiği bir
  kimlik eklenirse, durum değiştiren uçlarda CSRF koruması açılmalıdır.
- **JWT:** RS256 (RSA-2048). Özel anahtar yalnız kimlik servisinde; ana API JWKS'ten açık anahtarı alır. Doğrulananlar:
  imza, algoritma, `typ=at+jwt`, `iss`, `aud`, `exp`, `nbf`. Saat farkı için Spring'in varsayılan 60 sn toleransı
  geçerlidir.
- **Ömür 15 dk:** refresh token ve iptal listesi yok (zorunlu değil). Sonuç: pasifleştirilen veya rolü değiştirilen
  kullanıcının eldeki token'ı süresi dolana kadar çalışır; yeni giriş hemen reddedilir.
- **Parola:** Argon2id (16 bayt salt, 32 bayt özet, 16 MB, 2 tur, 1 iş parçacığı). Bilinmeyen kullanıcıda da özet
  doğrulaması yapılır; hatalı parola, bilinmeyen ve pasif hesap aynı 401 mesajını alır.
- **404 gizleme:** görülmemesi gereken kayıt var olmayanla aynı yanıtı verir.

## Servis ayrımı ve telafi
Kullanıcı/rol yönetimi kimlik servisindedir; POS verisi ana API'dedir. Masa açma/yeniden adlandırma/silme iki sistemi
etkiler ve ortak transaction yoktur (`TableServiceImpl`):
- hesap açıldıktan sonra yerel işlem geri alınırsa hesap silinir; ad değişikliği geri alınır;
- masa silmede hesap **commit sonrasında** silinir; kimlik servisi kapalıysa silme baştan 503 ile reddedilir;
- telafinin kendisi başarısız olursa yalnız günlüğe yazılır, elle düzeltme gerekir.

Ana API bu çağrılarda isteği yapan yöneticinin token'ını iletir; ayrı bir servis hesabı yoktur.

## Yapay zekâ
- **Model:** Ollama ile `qwen3:1.7b` ve `qwen3-embedding:0.6b`: yerel, açık lisanslı, küçük donanımda çalışabilecek
  boyutta; PDF'in önerdiği çift. Adlar ortam değişkeninden değişir.
- **Ek işlev:** yorum analizi (duygu, konu, 200 karakterlik özet). Çıktı `record`'a çevrilir, izinli değerler ve düz
  metin kuralı uygulamada doğrulanır; geçersizse 502 ve veri değişmez. E-posta ve uzun rakam dizileri maskelenir;
  model çağrısı transaction dışındadır; yorum bu arada değiştiyse sonuç yazılmaz (409).
- **Parça boyutu 500 / örtüşme 80 karakter:** bir konu (birkaç kural veya ürün) tek parçada kalır; 5 parça 4096
  belirteçlik pencereye sığar; 80 karakter yaklaşık bir cümledir. Parçalar başlık sınırını aşmaz (`KnowledgeChunker`).
- **topK = 5, eşik = 0.45:** `RAG_TOP_K`, `RAG_SIMILARITY_THRESHOLD` ile değişir. Gerçek modelle ölçülerek seçildi:
  bkz. [rag-degerlendirme.md](rag-degerlendirme.md).
- **Sorgu yönergesi:** `qwen3-embedding` sorgunun başında kısa bir görev yönergesi bekler
  (`pos.assistant.query-instruction`); belgeler yönergesiz embed edilir. Örneğin "Izgara köftenin içinde ne var?"
  sorusunda doğru parçanın skoru 0,38'den 0,59'a çıktı.
- **İndeks:** `SimpleVectorStore` dosyası + manifest (embedding modeli, parça ayarları, depo özeti, belge başına
  SHA-256). Yalnız değişen belge yeniden embed edilir; model veya parça ayarı değişirse baştan kurulur. Dosya geçici
  dosyadan taşınarak yazılır; ayrı vektör veritabanı sunucusu gerekmez.
- **Erişim:** izinli düzeyler token rollerinden hesaplanır; arama filtresi bu düzeylerle yapılır ve sonuçlar
  veritabanına karşı bir kez daha denetlenir.
- **Kaynak ve yetersiz kanıt:** yalnız o sorguda modele gönderilen parça kimlikleri kabul edilir, başlık
  veritabanından gelir. Parça yoksa model çağrılmaz; geçerli kaynak kalmazsa `answerable=false` ve sabit metin döner.
- **İstem enjeksiyonu:** sistem ve kullanıcı mesajı ayrı; belge ve soru etiketler içinde "veri" olarak, `<`, `>`, `&`,
  `"` kaçışlanarak verilir; çıktı JSON şemasına zorlanır (temperature 0). Asıl güvence modelden bağımsız erişim ve
  kaynak denetimidir: model kandırılsa da izinsiz belge bağlama hiç girmez.
- **Sınırlar:** soru 500, yorum 10-1000, modele giden metin 8000 karakter; çıktı 512 belirteç; bağlantı 3 sn, yanıt
  60 sn; yeniden deneme yok; kullanıcı başına dakikada 10 çağrı (429 + `Retry-After`), iki işlev ortak.

## Sürüm seçimleri
Spring Boot 4.1.2 ve Java 21 ara sınavdan devam eder (ders koşulu). Spring AI 2.0.2 Boot 4 ile kullanılan sürümdür.
MySQL 8.4 LTS; Ollama imajı `latest` yerine 0.40.26'ya sabitlendi. Sürümlerin tam listesi README'de.

## Bilinen riskler ve önlemler

| Risk | Mevcut önlem | Kalan / gerçek üretimde |
|---|---|---|
| Demo hesap ve tahmin edilebilir QR parolaları (`qr-masa-N`) | `SEED_DEMO_DATA=false` ile kapatılır; QR yenileme ucu | compose varsayılanı `true`; gerçek kurulumda kapatın |
| Girişte deneme sınırı yok | Argon2id maliyeti, başarısız giriş günlüğü | hız sınırı / kilitleme eklenmeli |
| HTTPS yok | yerel kullanım | TLS sonlandıran ters vekil |
| Token iptali yok | 15 dk ömür | iptal listesi |
| Kota ve SSE aboneleri bellekte | tek örnek için yeterli | çok örnekte paylaşılan depo |
| Tek imzalama anahtarı | kalıcı volume | anahtar döndürme (bkz. isletim.md) |
| `ddl-auto=update` | `DROP` yetkisi verilmez | Flyway + `validate`, yedek |
| Küçük model yanlış veya eksik yanıt verebilir | kaynak denetimi, `answerable=false`, analiz sonucu yalnız öneri alanı | insan kontrolü; alerjen için mutfağa danışma |
| Model yavaş (GPU'suz) | zaman aşımı → 504, CRUD etkilenmez | `AI_READ_TIMEOUT`, daha güçlü donanım |
