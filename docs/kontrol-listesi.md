# Gereklilik kontrol listesi (100 puan)

Kısaltmalar: `pos` = `src/main/java/com/restoran/pos`, `kimlik` = `kimlik-servisi/src/main/java/com/restoran/kimlik`.
Gösterim numaraları [gosterim.md](gosterim.md) adımlarıdır. Bu tablo maddelerin **nerede** karşılandığını gösterir;
canlı doğrulama sunum adımlarıyla yapılır.

## Geçiş koşulları
| Madde | Karşılayan | Gösterim |
|---|---|---|
| Mevcut işlevler, katmanlar, elle repository, constructor injection, Spring Data yok | `pos`, README §14 | 1, 5, 7 |
| Basic yerine JWT, ayrı kimlik servisi | `kimlik-servisi/`, `pos/config/SecurityConfig` | 0, 4 |

## Veri doğrulama (10)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 1 | DTO, `@Valid`, Bean Validation | `pos/dto/**`, controller'lar | 3 |
| 2 | Zorunluluk, uzunluk, aralık, regex, boşluk reddi | `dto/**` (`@NotBlank`, `@Size`, `@Min/@Max`, `@Pattern`) | 3.1 |
| 3 | Özel anotasyon | `validation/ValidDiscount`, `DiscountValidator` | 3.2 |
| 2 | PATCH doğrulaması | `validation/PatchNullBodyAdvice`, `util/PatchGuard`, servis `patch` metotları | 1.3, 3.3, 3.4 |
| 2 | Merkezi 400 ve ortak hata modeli | `exception/GlobalExceptionHandler`, `ApiError` | 3 |

## JPA ve Hibernate (20)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 2 | En az 4 iş entity'si | `entity/`: CustomerOrder, OrderItem, Product, Allergen, Bill, Payment, RestaurantTable, OrderReview, KnowledgeDocument | 1-7 |
| 3 | Üç ilişki türü, tek ve çift yönlü | [veri-modeli.md](veri-modeli.md) | 2, 6 |
| 4 | Doğrudan `@ManyToMany` + `@JoinTable` | `Product.allergens` / `Allergen.products` (`product_allergens`) | 2 |
| 2 | Sahip taraf, `mappedBy`, iki tarafı tutan metotlar | `Product`, `CustomerOrder`, `Bill` | 2 |
| 3 | REST ile ekle/güncelle/ilişkilendir/kaldır, `@Transactional` | Product, Order, Table, OrderReview servisleri | 1, 2, 5 |
| 2 | Cascade ve silme davranışı | veri-modeli.md "Silmede ne silinir" | 2.3, 5.7 |
| 2 | LAZY + `JOIN FETCH` | `repository/impl/*`; veri-modeli.md yükleme tablosu | 5 |
| 2 | DTO; döngü ve lazy hatası yok | `dto/**`, `open-in-view=false` | 5, 6 |

## Kimlik servisi ve JWT (12)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 1 | Ayrı uygulama, ayrı veritabanı | `kimlik-servisi/`, `docker/mysql/init` | 0 |
| 2 | DB'de kullanıcı/rol, Argon2id, pasif hesaba token yok | `AuthServiceImpl`, `kimlik/config` güvenlik ayarı, `UserAccount` | 0.2 |
| 2 | Kısa ömürlü asimetrik JWT | `security/TokenIssuer` | 0.1 |
| 1 | `sub iss aud iat exp roles scope` | `TokenIssuer` | 0.1 (token'ı çözerek) |
| 2 | Özel anahtar ayrı, JWKS | `RsaKeyProvider`, `GET /auth/jwks`, `kimlik-keys` volume | 10 |
| 1 | Resource Server, STATELESS, Bearer | `pos/config/SecurityConfig` | 4 |
| 3 | Algoritma, imza, typ, exp, nbf, iss, aud | `SecurityConfig.jwtDecoder` | 4.2 |

## Yetkilendirme ve sahiplik (13)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 2 | ≥3 rol, yetkiye çevirme, izin tablosu | `JwtCurrentUserConverter`, [izin-tablosu.md](izin-tablosu.md) | 4.3 |
| 2 | URL + `@PreAuthorize`; PATCH güncelleme izni | `SecurityConfig`, `service/impl/*` | 4.3, 5.5 |
| 2 | Sahip token `sub`'ından | `OrderServiceImpl.placeOrder`, `OrderReviewServiceImpl.create` | 5.1, 6.1 |
| 3 | Tüm erişim yolları; listede sorgu kısıtı | `AccessPolicy`, `OrderRepositoryImpl.search`, `OrderReviewRepositoryImpl.search`, `ReviewAnalysisServiceImpl` | 5, 6.5, 6.6 |
| 2 | 401/403/404, ortak JSON | `RestAuthenticationEntryPoint`, `RestAccessDeniedHandler` | 4, 5 |
| 1 | CORS ve OPTIONS | `SecurityConfig.corsConfigurationSource` | `OPTIONS /api/orders` + `Origin` |
| 1 | CSRF gerekçesi | [teknik-kararlar.md](teknik-kararlar.md#güvenlik) | – |

## Spring AI ile yerel model (10)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 2 | Yerel model, `ChatClient` | `ai/AiGateway`, compose `ollama` | 6.4 |
| 2 | RAG dışı işlev, ayrı çağrılır | `ReviewAnalysisServiceImpl` | 6.4 |
| 1 | Sistem/kullanıcı ayrımı, şablon | `ReviewAnalysisServiceImpl`, `RagMenuAssistant` | – |
| 2 | Yapılandırılmış ve doğrulanan çıktı | `Draft` record'ları + doğrulama | 6.4 |
| 1 | Önce yetki, asgari veri | `@PreAuthorize`, maskeleme | 6.5 |
| 2 | Uzunluk, süre, kota; 429/502/503/504; CRUD sürer | `AiGateway`, `AiQuota`, `AiConfig`, `AiException` | 9 |

## RAG (20)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 1 | ≥5 belge, ≥2 düzey | `src/main/resources/knowledge/` (8 belge, 3 düzey) | 8 |
| 2 | Temizleme, ≥20 parça, gerekçe, üst veri | `KnowledgeChunker`, `KnowledgeIndex` | indeks yanıtındaki parça sayısı |
| 3 | Yerel embedding, depo, tekrar önleme | `KnowledgeIndex` (SimpleVectorStore + manifest) | `POST /api/assistant/index` iki kez |
| 4 | Aramada erişim filtresi | `KnowledgeIndex.search`, `AccessLevel.allowedFor` | 8.2-8.4 |
| 3 | Yapılandırılabilir topK/eşik, ayrı bağlam | `RagMenuAssistant` | 8.1 |
| 3 | Sunucuda kaynak doğrulama | `RagMenuAssistant.generate` | 8.1 |
| 2 | Yetersiz kanıt | `AssistantAnswerResponse.notFound` | 8.3 |
| 2 | İstem enjeksiyonu savunması | `RagMenuAssistant` istemi, `AiGateway.escape` | 8.5 |

## Yapılandırma, Docker, işletim (15)
| Puan | Madde | Karşılayan | Gösterim |
|---|---|---|---|
| 1 | dev/prod, farklar | `application-{dev,prod}.yml`, [isletim.md](isletim.md#profiller) | – |
| 2 | Dış yapılandırma, `.env.example` | `.env.example`, `docker-compose.yml` | – |
| 1 | Sır yok; anahtar üretimi | `.gitignore`, `.dockerignore`, `RsaKeyProvider`, isletim.md | – |
| 2 | İki Dockerfile, `.dockerignore`, tek compose | kök ve `kimlik-servisi/` | README §3 |
| 3 | `docker compose up --build`, servis adları, healthcheck | `docker-compose.yml` | `docker compose ps` |
| 2 | Boş DB'den şema/veri, kalıcı volume | init betiği, `DataInitializer`, volume'lar | 10 |
| 1 | Container'dan modele erişim; model kapalıyken çalışma | `OLLAMA_BASE_URL` | 9 |
| 2 | health/info/liveness/readiness, yetkili yönetim | `application.yml`, isletim.md | 9.4 |
| 1 | İstek kimliği ve günlük; hassas veri yok | `RequestLoggingFilter` | 9.5 |

## Teslim dosyaları
| Dosya | Durum / yer |
|---|---|
| Kaynak ve kurulum dosyaları | depo |
| Şema ve başlangıç verileri | `docs/sema/*.sql`, `DataSeedServiceImpl`, `knowledge/`; kimlik servisinin tohum sınıfı |
| ER diyagramı, izin tablosu | veri-modeli.md, izin-tablosu.md |
| OpenAPI / Swagger, token adımları | iki serviste `/swagger-ui.html`, README §7 |
| Postman koleksiyonu | `postman/` |
| Çalıştırma rehberi, teknik kararlar | README.md, teknik-kararlar.md |
| RAG belgeleri ve 12 soru sonucu | `knowledge/`, [rag-degerlendirme.md](rag-degerlendirme.md) |
