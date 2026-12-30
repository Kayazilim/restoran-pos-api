# İzin tablosu

Rol → yetki eşlemesi kimlik servisindedir (`SystemRoles`) ve token'a `roles` + `scope` olarak yazılır. Ana API
`roles` değerlerini `ROLE_X`, `scope` değerlerini aynen authority yapar. Denetim iki düzeyde: `SecurityConfig`
(URL + metot) ve `@PreAuthorize`; kayıt sahipliği `AccessPolicy` ve sorgu koşullarındadır.

Sütunlar: **M** = MUSTERI, **G** = GARSON, **K** = KASIYER, **Mu** = MUTFAK, **Y** = YONETICI.

## Rol × işlem

| İşlem (yetki) | M | G | K | Mu | Y |
|---|:-:|:-:|:-:|:-:|:-:|
| Menü ve alerjen okuma (`MENU_READ`) | ✓ | ✓ | ✓ | ✓ | ✓ |
| Ürün okuma (`PRODUCT_READ`) | | | | | ✓ |
| Ürün/alerjen ekleme, güncelleme, ilişki (`PRODUCT_WRITE`) | | | | | ✓ |
| Ürün/alerjen silme (`PRODUCT_DELETE`) | | | | | ✓ |
| Masa okuma (`TABLE_READ`) | ✓ | ✓ | ✓ | | ✓ |
| Masa ekleme/güncelleme/QR (`TABLE_WRITE`), silme (`TABLE_DELETE`) | | | | | ✓ |
| Sipariş okuma (`ORDER_READ`) | ✓ | ✓ | ✓ | | ✓ |
| Sipariş verme/güncelleme (`ORDER_WRITE`) | ✓ (yalnız verme) | ✓ | | | |
| Sipariş silme (`ORDER_DELETE`) | | ✓ | | | |
| Mutfak görünümü ve durum (`KITCHEN_READ/WRITE`) | | | | ✓ | |
| Adisyon okuma (`BILL_READ`) | ✓ | ✓ | ✓ | | ✓ |
| Ödeme alma, adisyon kapatma (`BILL_WRITE`) | | | ✓ | | |
| Satış raporu (`REPORT_READ`) | | | | | ✓ |
| Yorum okuma (`REVIEW_READ`) | ✓ | ✓ | ✓ | | ✓ |
| Yorum yazma/güncelleme (`REVIEW_WRITE`) | ✓ | | | | |
| Yorum silme (`REVIEW_DELETE`) | ✓ | | | | ✓ |
| Yorum analizi (`REVIEW_ANALYZE`) | | | | | ✓ |
| Belge asistanı (`ASSISTANT_USE`) | ✓ | ✓ | ✓ | ✓ | ✓ |
| Belge yönetimi, indeksleme (`KNOWLEDGE_*`) | | | | | ✓ |
| Kullanıcı ve rol yönetimi (`USER_*`, `ROLES_*`) | | | | | ✓ |
| Actuator metrikleri (`ACTUATOR_READ`) | | | | | ✓ |
| Tüm masaların kayıtları (`ALL_TABLES_ACCESS`) | | | ✓ | | ✓ |

## Rol × kayıt düzeyi

| Kayıt | M (masa hesabı) | G | K | Mu | Y |
|---|---|---|---|---|---|
| Sipariş | kendi masasının **açık adisyonundakiler** | kendi açtığı **veya** atanmış masasındakiler | tümü (okuma) | tümü, mutfak görünümünde (fiyatsız) | tümü (okuma) |
| Masa | yalnız kendi masası | atanmış masaları | tümü | – | tümü |
| Adisyon | kendi masasının açık adisyonu | atanmış masalarının adisyonları | tümü | – | tümü (okuma) |
| Yorum okuma | açık adisyondaki **kendi** yorumu | erişebildiği siparişlerin yorumları | tümü | – | tümü |
| Yorum yazma/değiştirme | kendi verdiği, `READY` durumundaki sipariş; sipariş başına bir | – | – | – | – |
| Yorum silme | kendi yorumu | – | – | – | herhangi biri |

- Sahip, istek gövdesinden alınmaz: `orders.owner_sub` ve `order_reviews.owner_sub` token'daki `sub`'dan yazılır ve
  güncellenemez.
- Müşteri verdiği siparişi değiştiremez/silemez (403). Garsonun değişiklik/silmesi yalnız `CONFIRMED` siparişte (409).
- Masa hesabı oturumlar arasında paylaşıldığından müşteri kapanmış adisyonun sipariş ve yorumlarını göremez.

## Rol × belge düzeyi

| Belge düzeyi | M | G | K | Mu | Y | Örnek belgeler |
|---|:-:|:-:|:-:|:-:|:-:|---|
| `GENEL` | ✓ | ✓ | ✓ | ✓ | ✓ | K-01 menü, K-02 alerjen, K-03 koşullar, K-04 yorum derlemesi |
| `PERSONEL` | | ✓ | ✓ | ✓ | ✓ | K-05 hijyen, K-06 kasa/indirim |
| `YONETIM` | | | | | ✓ | K-07 tedarik/fiyat, K-08 ücret/disiplin |

`/api/knowledge-documents` uçları (ham belge) yalnız yöneticiye açıktır; diğer roller belgeye ancak asistan ve arama
üzerinden, izinli düzeyle erişir.

## 401 / 403 / 404

1. Token yok, bozuk, imzası/`typ`/`iss`/`aud`/süresi hatalı → **401** (`WWW-Authenticate: Bearer`).
2. Token geçerli ama işlem yetkisi yok → **403**. Bu denetim kayda bakmadan yapılır.
3. İşlem yetkisi var ama kayıt görülmemeli → **404**, var olmayan kayıtla aynı mesaj.

## Aynı rol, farklı sahip (PDF'deki Ayşe/Can örneği: garson1 = Ayşe, garson2 = Can)

| İstek | Beklenen |
|---|---|
| garson1, masa 1'de açtığı siparişi okur | 200 |
| garson2 aynı siparişi okur / günceller / siler | 404 |
| garson2 sipariş listesini açar | 200, garson1'in siparişi listede yok |
| kasiyer (okuma var, silme yok) siparişi siler | 403, veri değişmez |
| yonetici aynı siparişi okur | 200 |
