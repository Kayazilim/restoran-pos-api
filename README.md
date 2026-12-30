# Restoran POS API

Sunucu Uygulama Geliştirme (YZMSEC319) final projesi. Kafe/restoran için sipariş, mutfak, adisyon ve ödeme API'si;
ayrı bir kimlik servisinin ürettiği JWT ile yetkilendirme, yerel model (Ollama) ile sipariş yorumu analizi ve
erişim düzeyli, kaynak gösteren belge asistanı (RAG).

## Belgeler

| Belge | İçerik |
|---|---|
| [docs/veri-modeli.md](docs/veri-modeli.md) | ER diyagramları, ilişkiler, cascade ve yükleme |
| [docs/izin-tablosu.md](docs/izin-tablosu.md) | Rol × işlem, kayıt ve belge düzeyi |
| [docs/teknik-kararlar.md](docs/teknik-kararlar.md) | Tasarım kararları, riskler ve önlemler |
| [docs/isletim.md](docs/isletim.md) | Profiller, ortam değişkenleri, sağlık uçları, anahtar ve veri kalıcılığı |
| [docs/gosterim.md](docs/gosterim.md) | Sunum adımları ve beklenen sonuçlar |
| [docs/kontrol-listesi.md](docs/kontrol-listesi.md) | Gereklilik maddeleri → kod |
| [docs/rag-degerlendirme.md](docs/rag-degerlendirme.md) | 12 soruluk RAG değerlendirmesi (gerçek yanıtlar) |
| [docs/sema/](docs/sema/) | İki veritabanının SQL şeması (çalışan sistemden alındı) |

## 1. Mimari

```mermaid
flowchart LR
    I["İstemci (Postman / Swagger)"]
    K["kimlik-servisi :8081"]
    A["ana API :8080"]
    DBK[("MySQL: restoran_kimlik")]
    DBP[("MySQL: restoran_pos")]
    O["Ollama :11434"]
    V[("RAG indeksi (dosya)")]
    I -->|"POST /auth/login"| K
    I -->|"Bearer JWT"| A
    A -->|"GET /auth/jwks"| K
    A -->|"garson doğrulama, masa hesapları"| K
    K --> DBK
    A --> DBP
    A --> O
    A --> V
```

İki uygulama aynı MySQL sunucusunda ayrı veritabanı ve ayrı veritabanı kullanıcısı kullanır; aralarında yabancı
anahtar yoktur, bağ token'daki `sub` değeridir. İçeride katmanlar: `controller → service (arayüz + impl) →
repository (arayüz + impl, EntityManager) → MySQL`.

## 2. Ön koşullar ve sürümler

| Bileşen | Sürüm |
|---|---|
| Docker Desktop + Compose v2 | zorunlu (hızlı başlangıç için tek gereksinim) |
| Java (yalnız Docker'sız çalıştırmada) | 21 |
| Spring Boot | 4.1.2 |
| Spring AI | 2.0.2 |
| springdoc-openapi | 3.2.0 |
| Bouncy Castle (Argon2, kimlik servisi) | 1.86 |
| MySQL | 8.4 (compose imajı) |
| Ollama | 0.40.26 (compose imajı) |
| Modeller | `qwen3:1.7b` (üretim), `qwen3-embedding:0.6b` (embedding) |

Maven kurmak gerekmez (`mvnw`). Model indirme için internet ve disk alanı gerekir.

## 3. Hızlı başlangıç

PowerShell:

```powershell
Copy-Item .env.example .env      # "degistirin-..." değerlerini değiştirin
docker compose up --build -d
docker compose --profile modeller run --rm ollama-modeller   # modeller, bir kez
docker compose ps
```

bash:

```bash
cp .env.example .env             # "degistirin-..." değerlerini değiştirin
docker compose up --build -d
docker compose --profile modeller run --rm ollama-modeller
docker compose ps
```

Model ilk kullanımda belleğe yüklenir; yavaş bilgisayarda bu 1-2 dakika sürebilir ve ilk yapay zekâ isteği 504
dönebilir. Önceden ısıtmak için (iki kabukta aynı):

```powershell
docker compose exec ollama ollama run qwen3:1.7b "merhaba"
```

NVIDIA ekran kartı varsa isteğe bağlı hızlandırma:
`docker compose -f docker-compose.yml -f docker/ollama/gpu.yml up -d`

Sonra belgeleri indeksleyin (yönetici token'ı gerekir, bkz. [Token alma](#7-token-alma)):

```bash
curl -X POST http://localhost:8080/api/assistant/index -H "Authorization: Bearer $TOKEN"
```

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/assistant/index -Headers @{ Authorization = "Bearer $token" }
```

Yanıtta belge, parça, yeni embed edilen, yeniden kullanılan ve silinen parça sayıları döner.

- **3306 doluysa** `.env` içinde `MYSQL_PORT=3307` gibi boş bir port verin. 8080/8081/11434 için `API_PORT`,
  `KIMLIK_PORT`, `OLLAMA_PORT` (API portu değişirse `POS_QR_BASE_URL` da güncellenmeli).
- **Ara sınavın veritabanı kullanılmaz.** Bu kurulum `restoran-pos-final-mysql` volume'unu boş başlatır; ara sınavdan
  kalan `restoran-pos-api_mysql-data` volume'una dokunmaz.
- Veritabanı parolaları volume ilk oluşturulurken yazılır; `.env` sonradan değişirse eski parola geçerli kalır.

## 4. Servis adresleri

| Ne | Adres |
|---|---|
| Ana API | http://localhost:8080 |
| Ana API Swagger / OpenAPI | http://localhost:8080/swagger-ui.html , `/v3/api-docs` |
| Kimlik servisi | http://localhost:8081 |
| Kimlik Swagger | http://localhost:8081/swagger-ui.html |
| JWKS (açık anahtar) | http://localhost:8081/auth/jwks |
| Sağlık | `/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` (iki portta) |
| Bilgi / metrikler | `/actuator/info` (açık), `/actuator/metrics` (yalnız yönetici) |
| MySQL, Ollama | yalnız 127.0.0.1 (`MYSQL_PORT`, `OLLAMA_PORT`) |

Compose varsayılanı `prod` profilidir ve Swagger yalnız `SWAGGER_ENABLED=true` iken açılır (`.env.example`'da `true`).

## 5. Profil seçimi

`SPRING_PROFILES_ACTIVE=dev|prod`. Aynı jar/imaj ile, yeniden derlemeden değişir. Profil verilmezse `dev`
(yerel varsayılanlar, DEBUG günlük, Swagger açık); compose `prod` verir (zorunlu ayarların varsayılanı yok, sınırlı
günlük, hata ayrıntısı kapalı). İki profilde de kimlik ve yetki denetimi aynıdır. Ayrıntı:
[docs/isletim.md](docs/isletim.md).

## 6. Değerlendirme hesapları

`SEED_DEMO_DATA=true` iken (varsayılan) oluşturulan **demo** hesaplar:

| Kullanıcı | Parola | Rol | Not |
|---|---|---|---|
| `yonetici` | `Yonetici123!` | YONETICI | |
| `garson1` | `Garson123!` | GARSON | Masa 1-3 |
| `garson2` | `Garson123!` | GARSON | Masa 4-6 |
| `kasiyer` | `Kasiyer123!` | KASIYER | |
| `mutfak` | `Mutfak123!` | MUTFAK | |
| `pasif.garson` | `Garson123!` | GARSON | Pasif: giriş 401 |
| `masa-1` … `masa-6` | `qr-masa-1` … `qr-masa-6` | MUSTERI | Masadaki QR hesabı |

## 7. Token alma

Token 15 dakika geçerlidir (`JWT_TTL_MINUTES`). Yenileme (refresh) ucu yoktur; süre dolunca yeniden giriş yapılır.

bash (curl):

```bash
curl -s http://localhost:8081/auth/login -H "Content-Type: application/json" \
     -d '{"username":"yonetici","password":"Yonetici123!"}'
TOKEN="yanittaki-accessToken-degeri"
curl -s http://localhost:8080/api/products -H "Authorization: Bearer $TOKEN"
```

PowerShell:

```powershell
$token = (Invoke-RestMethod -Method Post http://localhost:8081/auth/login -ContentType 'application/json' `
          -Body '{"username":"yonetici","password":"Yonetici123!"}').accessToken
Invoke-RestMethod http://localhost:8080/api/products -Headers @{ Authorization = "Bearer $token" }
```

Swagger UI: kimlik Swagger'ında (8081) `POST /auth/login` çalıştırın → `accessToken` değerini kopyalayın →
istenen Swagger'da **Authorize** → yalnız token'ı yapıştırın (`Bearer` öneki yazılmaz).

Postman: `postman/Restoran-POS-API.postman_collection.json` dosyasını içe aktarın; önce giriş isteğini çalıştırın.
Dönen token koleksiyon değişkenine aktarılır ve korumalı istekler onu kullanır. Teslimden/paylaşımdan önce
değişkenlerdeki gerçek token değerlerini temizleyin.

## 8. Docker'sız çalıştırma (iki uygulama)

Yalnız MySQL (ve isteğe bağlı Ollama) Docker'da:

```powershell
docker compose up -d mysql ollama
```

Uygulamalar `.env` dosyasını okumaz; değişkenleri terminalde verin. İki veritabanı kullanıcısı farklıdır.

```powershell
# 1. terminal: kimlik servisi
cd kimlik-servisi
$env:DB_USERNAME = "kimlik_user"; $env:DB_PASSWORD = "<KIMLIK_DB_PASSWORD>"
.\mvnw.cmd spring-boot:run

# 2. terminal: ana API (kök dizin)
$env:DB_USERNAME = "pos_user"; $env:DB_PASSWORD = "<DB_PASSWORD>"
.\mvnw.cmd spring-boot:run
```

```bash
(cd kimlik-servisi && DB_USERNAME=kimlik_user DB_PASSWORD='<KIMLIK_DB_PASSWORD>' ./mvnw spring-boot:run)
DB_USERNAME=pos_user DB_PASSWORD='<DB_PASSWORD>' ./mvnw spring-boot:run      # ikinci terminalde
```

MySQL portu farklıysa iki uygulamada da `DB_URL` verin. İmzalama anahtarı ilk açılışta
`kimlik-servisi/keys/jwt-private.pem` olarak üretilir (Git'e girmez). Testler (H2, gerçek model gerekmez):
`.\mvnw.cmd test` ve `kimlik-servisi` içinde aynı komut.

## 9. Uç noktalar

Kimlik servisi (8081):

| Metot ve yol | Açıklama |
|---|---|
| `POST /auth/login`, `GET /auth/jwks` | Giriş, açık anahtar (kimliksiz) |
| `GET/POST /api/users`, `GET/PUT/PATCH/DELETE /api/users/{id}` | Personel hesapları |
| `PUT /api/users/{id}/password`, `GET /api/users/by-sub/{sub}` | Parola, `sub` ile kullanıcı |
| `GET/POST /api/roles`, `GET/PUT/PATCH/DELETE /api/roles/{id}`, `GET /api/permissions` | Rol ve yetkiler |
| `POST /api/table-accounts`, `PUT/DELETE /api/table-accounts/{sub}`, `POST /api/table-accounts/{sub}/secret` | Masa (QR) hesapları; ana API çağırır |

Ana API (8080):

| Metot ve yol | Açıklama |
|---|---|
| `GET /api/menu`, `GET /api/menu/{id}` | Menü |
| `GET/POST /api/products`, `GET/PUT/PATCH/DELETE /api/products/{id}` | Ürün, fiyat, stok |
| `GET /api/products/{id}/allergens`, `PUT/DELETE /api/products/{id}/allergens/{allergenId}` | İlişki ekle/kaldır |
| `GET/POST /api/allergens`, `GET/PUT/PATCH/DELETE /api/allergens/{id}` | Alerjen tanımları |
| `GET/POST /api/tables`, `GET/PUT/PATCH/DELETE /api/tables/{id}`, `POST /api/tables/{id}/qr-code` | Masalar |
| `GET/POST /api/orders`, `GET/PUT/PATCH/DELETE /api/orders/{id}` | Siparişler (POST: `Idempotency-Key` zorunlu) |
| `GET/POST/PUT/PATCH/DELETE /api/orders/{orderId}/review` | Sipariş yorumu |
| `GET /api/reviews`, `GET /api/reviews/{id}`, `POST /api/reviews/{id}/analysis` | Yorumlar; yapay zekâ analizi |
| `GET /api/kitchen/orders`, `GET/PATCH /api/kitchen/orders/{id}`, `GET /api/kitchen/stream` | Mutfak; SSE bildirimi |
| `GET /api/bills`, `GET/PATCH /api/bills/{id}`, `GET/POST /api/bills/{id}/payments` | Adisyon ve ödeme |
| `GET /api/reports/sales` | Satış raporu |
| `POST /api/assistant/questions` | RAG soru-cevap |
| `POST /api/assistant/search` | Model kullanmadan izinli belgelerde arama |
| `POST /api/assistant/index` | İndeksi belgelerle eşitle |
| `GET/POST /api/knowledge-documents`, `GET/PUT/PATCH/DELETE /api/knowledge-documents/{id}` | Asistan belgeleri |

## 10. Hata modeli

İki serviste aynıdır; boş alanlar yazılmaz.

```json
{
  "timestamp": "2026-12-30T10:15:30Z",
  "status": 400,
  "error": "Bad Request",
  "message": "...",
  "path": "/api/products",
  "requestId": "3f0c...",
  "fieldErrors": [ { "field": "price", "message": "Fiyat 0'dan büyük olmalıdır" } ],
  "details": []
}
```

| Kod | Anlamı |
|---|---|
| 400 | Doğrulama, bozuk JSON, eksik başlık, PATCH'te açık `null` |
| 401 | Token yok/geçersiz/süresi dolmuş; hatalı veya pasif hesapla giriş |
| 403 | Kimlik geçerli, işlem izni yok |
| 404 | Kayıt yok **veya görme yetkiniz yok** (aynı mesaj) |
| 405 / 415 | Yanlış metot / içerik tipi |
| 409 | Stok, sürüm/kilit çakışması, iş kuralı, benzersizlik |
| 429 | Yapay zekâ kotası doldu (`Retry-After`) |
| 500 | Beklenmeyen hata |
| 502 | Model geçersiz çıktı üretti |
| 503 | Model veya kimlik servisine ulaşılamıyor |
| 504 | Model süresinde yanıt vermedi |

Her yanıtta `X-Request-Id` başlığı bulunur ve günlükteki satırla eşleşir.

## 11. Veri kalıcılığı

`docker compose down` (**`-v` olmadan**) ve `docker compose up -d` sonrasında kayıtlar, imzalama anahtarı, indeks ve
modeller korunur. `down -v` hepsini siler. Gösterim adımları: [docs/isletim.md](docs/isletim.md#veri-kalıcılığını-gösterme).

## 12. Sorun giderme

| Belirti | Neden / çözüm |
|---|---|
| `.env dosyasında ... tanımlayın` | `.env` yok veya zorunlu parola boş |
| `port is already allocated` | `MYSQL_PORT` / `API_PORT` / `KIMLIK_PORT` / `OLLAMA_PORT` değiştirin |
| `Access denied` (MySQL) | Parola volume oluşturulduktan sonra değişmiş; eski parolayı kullanın (ya da veriyi gözden çıkarıp `down -v`) |
| Yapay zekâ ucunda 503 | `ollama` çalışmıyor veya modeller indirilmemiş |
| Yapay zekâ ucunda 504 | Model bu bilgisayarda yavaş; `AI_READ_TIMEOUT` artırın |
| Her istekte 401 | Token süresi dolmuş veya `JWT_ISSUER` iki serviste farklı |
| Swagger 404 | `prod` profilinde `SWAGGER_ENABLED=true` gerekir |
| Üretim profilinde açılmıyor | Günlük eksik ortam değişkenlerinin adını yazar |

Günlükler: `docker compose logs -f api kimlik`.

## 13. Proje yapısı

```
.
├── docker-compose.yml, Dockerfile, .env.example, docker/mysql/init/
├── kimlik-servisi/                 bağımsız Spring Boot uygulaması (com.restoran.kimlik)
├── src/main/java/com/restoran/pos/ ana API
│   ├── controller/  dto/  service/(impl)  repository/(impl)  entity/
│   ├── security/  config/  exception/  validation/
│   └── ai/  assistant/  identity/  notification/  bootstrap/  util/
├── src/main/resources/             application*.yml, knowledge/ (8 belge)
├── postman/
└── docs/
```

## 14. Ara sınav gerekliliklerinin koddaki yeri

| Gereklilik | Yer |
|---|---|
| Controller / Service / Repository katmanları (arayüz + impl) | `controller/`, `service/` + `service/impl/`, `repository/` + `repository/impl/` |
| Elle yazılmış repository + `EntityManager` (Spring Data yok) | `repository/impl/*RepositoryImpl` |
| Constructor injection | tüm bileşenler (alan enjeksiyonu yok) |
| `@Lazy` | `AssistantServiceImpl` constructor'ı, `RagMenuAssistant` |
| `@Primary` | `RagMenuAssistant` |
| `@Qualifier` | `AssistantServiceImpl` (`KeywordMenuAssistant`), `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler` |
| `@PostConstruct` / `@PreDestroy` | `SseKitchenNotifier`, `RagMenuAssistant` |
| Constructor'da `@Value` | ör. `OrderServiceImpl`, `AiGateway`, `KnowledgeChunker`, `TableServiceImpl` |
| Actuator | `application.yml` → `management`, `SecurityConfig` |
| OpenAPI / Swagger | `OpenApiConfig`, controller'lardaki `@Operation` |
