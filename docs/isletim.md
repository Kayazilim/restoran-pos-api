# İşletim

## Başlatma

```bash
cp .env.example .env        # "degistirin-..." değerlerini değiştirin
docker compose up --build -d
docker compose --profile modeller run --rm ollama-modeller   # modeller, bir kez
docker compose ps
```

Modeller indirilmeden de sistem açılır; yalnız yapay zekâ uçları 503 döner.

**Başlangıç sırası:** `mysql` (init betikleri bitip iki kullanıcı kendi veritabanına TCP ile bağlanınca healthy)
→ `kimlik` (readiness) → `api` (readiness). `ollama` bağımsız başlar; `api` onu beklemez.

`down` verileri korur. `down -v` MySQL verisini, imzalama anahtarını, RAG indeksini **ve indirilmiş modelleri**
(`restoran-pos-ollama`) siler.

## Profiller

| | `dev` (yerelde varsayılan) | `prod` (compose varsayılanı) |
|---|---|---|
| Veritabanı ayarları | yerel MySQL varsayılanları | varsayılan yok (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`) |
| Diğer zorunlular | yok | `JWT_ISSUER`; ana API'de ayrıca `JWT_JWKS_URI`, `IDENTITY_BASE_URL`, `OLLAMA_BASE_URL` |
| Günlük | uygulama DEBUG | root WARN, uygulama INFO |
| Swagger | açık | kapalı; `SWAGGER_ENABLED=true` ile açılır |
| Hata ayrıntısı | Spring varsayılanı | kapalı |
| Sağlık ayrıntısı | yalnız YONETICI | kapalı |

Testler `test` profiliyle H2 üzerinde çalışır; `dev` yalnız hiçbir profil seçilmediğinde devreye girer.

## Ortam değişkenleri

| Değişken | Varsayılan (compose) | Açıklama |
|---|---|---|
| `MYSQL_ROOT_PASSWORD` | zorunlu | MySQL root parolası |
| `DB_USERNAME` / `DB_PASSWORD` | `pos_user` / zorunlu | Yalnız `restoran_pos` yetkili kullanıcı |
| `KIMLIK_DB_USERNAME` / `KIMLIK_DB_PASSWORD` | `kimlik_user` / zorunlu | Yalnız `restoran_kimlik` yetkili kullanıcı |
| `DB_URL` | compose verir | JDBC adresi; ana API'de `sessionVariables=innodb_lock_wait_timeout=5` içermeli |
| `SPRING_PROFILES_ACTIVE` | `prod` | `dev` / `prod` |
| `SWAGGER_ENABLED` | `false` | prod'da Swagger UI |
| `SEED_DEMO_DATA` | `true` | Demo verisi |
| `MYSQL_PORT`, `API_PORT`, `KIMLIK_PORT`, `OLLAMA_PORT` | 3306, 8080, 8081, 11434 | Host portları (MySQL ve Ollama yalnız 127.0.0.1) |
| `JWT_ISSUER` | `http://localhost:8081` | Token `iss`; iki serviste aynı |
| `JWT_AUDIENCE` | `.env`: `API_JWT_AUDIENCE`, `KIMLIK_JWT_AUDIENCE` | API: `restoran-pos-api`, kimlik: `restoran-kimlik` |
| `JWT_TTL_MINUTES` | `15` | Token ömrü |
| `JWT_JWKS_URI`, `IDENTITY_BASE_URL` | `.env`: `COMPOSE_JWKS_URI`, `COMPOSE_IDENTITY_URL` | Kimlik servisinin iç adresi |
| `JWT_PRIVATE_KEY_PATH` | `/app/keys/jwt-private.pem` | Özel anahtar (yalnız kimlik) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,http://localhost:5173` | İzinli kaynaklar |
| `POS_QR_BASE_URL` | `http://localhost:8080/qr` | QR kök adresi |
| `OLLAMA_BASE_URL` | `http://ollama:11434` | Model sunucusu |
| `AI_CHAT_MODEL`, `AI_EMBEDDING_MODEL` | `qwen3:1.7b`, `qwen3-embedding:0.6b` | Model adları |
| `AI_REQUESTS_PER_MINUTE`, `AI_READ_TIMEOUT` | `10`, `60s` | Kota ve zaman aşımı |
| `RAG_TOP_K`, `RAG_SIMILARITY_THRESHOLD` | `3`, `0.45` | Getirme ayarları |
| `OLLAMA_KEEP_ALIVE` | `2h` | Modelin son kullanımdan sonra bellekte kalma süresi |
| `RAG_INDEX_PATH` | `/app/data/rag-index.json` | Vektör indeksi |

## Sağlık uçları

`/actuator/health`, `/actuator/health/liveness`, `/actuator/health/readiness` (8080 ve 8081, kimlik doğrulamasız).

| Kesinti | liveness | readiness | Etki |
|---|---|---|---|
| Veritabanı | UP | **DOWN** (5 sn içinde 503) | İstek karşılanamaz; yeniden başlatma gerekmez, DB dönünce düzelir |
| Ollama / model yok | UP | UP | Yalnız yapay zekâ uçları hata döner (503/504) |
| Kimlik servisi | UP | UP (API) | Yeni giriş ve masa hesabı işlemleri yapılamaz |

Ollama ve kimlik servisi bilerek readiness'e dahil değildir: tek bir bağımlılık yüzünden tüm POS durmamalıdır.
Compose healthcheck'leri readiness ucunu kullanır (`unhealthy` olmak konteyneri yeniden başlatmaz).

## İmzalama anahtarı

Kimlik servisi ilk açılışta `kimlik-keys` volume'unda RSA-2048 anahtarı üretir ve sonraki açılışlarda aynısını
yükler (`kid` değişmez). Anahtar imaja, depoya veya API konteynerine girmez.

Yenileme (tek anahtar tutulur; eski token'lar geçersizleşir, kullanıcılar yeniden giriş yapar):

```bash
docker compose exec kimlik rm /app/keys/jwt-private.pem
docker compose restart kimlik
docker compose restart api     # önbellekteki eski açık anahtarı bırakması için
```

## Veri kalıcılığını gösterme

1. `curl http://localhost:8081/auth/jwks` ile `kid` değerini not edin; uygulamadan bir kayıt (ör. ürün) ekleyin.
2. `docker compose down` (**`-v` olmadan**), sonra `docker compose up -d`.
3. Eklenen kayıt duruyor ve `kid` aynı olmalıdır.
4. `docker volume ls --filter name=restoran-pos` volume'ları gösterir.

Ara sınavın `restoran-pos-api_mysql-data` volume'una bu kurulum dokunmaz.

## Prod'da `ddl-auto=update` kararı

Projede Flyway/Liquibase gibi bir göç aracı yoktur; `validate` seçilseydi boş bir veritabanıyla ilk kurulum
açılamazdı. `update` tek komutla kurulum sağlar ve veriyi silmez.

Riskleri: sütun/tablo silmez ve yeniden adlandırmaz (eski sütunlar kalır), veri dönüştürmez, dolu tabloya
`NOT NULL` sütun eklerken başarısız olabilir veya boş değer bırakabilir, değişiklikler sürümlenmez ve geri
alınamaz. Ayrıca uygulama kullanıcılarına `CREATE`/`ALTER` yetkisi gerekir (`DROP` verilmez). Gerçek üretimde
göç aracı + `validate` kullanılmalı, şema güncellemeden önce yedek alınmalıdır.
