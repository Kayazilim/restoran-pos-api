# Veri modeli

Şema Hibernate tarafından oluşturulur (`ddl-auto=update`). İki veritabanı vardır ve aralarında yabancı anahtar yoktur.

## Ana API: `restoran_pos`

```mermaid
erDiagram
    restaurant_tables ||--o{ orders : "table_id"
    restaurant_tables ||--o{ bills : "table_id"
    bills ||--o{ orders : "bill_id"
    bills ||--o{ payments : "bill_id"
    orders ||--|{ order_items : "order_id"
    products ||--o{ order_items : "product_id"
    orders ||--o| order_reviews : "order_id"
    products ||--o{ product_allergens : "product_id"
    allergens ||--o{ product_allergens : "allergen_id"

    restaurant_tables {
        bigint id PK
        int table_number UK
        int capacity
        varchar location
        boolean active
        varchar waiter_sub
        varchar waiter_name
        varchar customer_sub UK
        bigint version
    }
    bills {
        bigint id PK
        bigint table_id FK
        varchar status
        decimal total_amount
        decimal paid_amount
        datetime opened_at
        datetime closed_at
        varchar closed_by_sub
        varchar closed_by_name
        bigint version
    }
    orders {
        bigint id PK
        bigint table_id FK
        bigint bill_id FK
        varchar owner_sub
        varchar owner_name
        varchar channel
        varchar status
        varchar note
        varchar idempotency_key UK
        decimal total_amount
        bigint version
    }
    order_items {
        bigint id PK
        bigint order_id FK
        bigint product_id FK
        varchar product_name
        decimal unit_price
        int quantity
        decimal line_total
        varchar note
    }
    payments {
        bigint id PK
        bigint bill_id FK
        decimal amount
        varchar method
        varchar received_by_sub
        varchar received_by_name
        varchar idempotency_key UK
        datetime created_at
    }
    order_reviews {
        bigint id PK
        bigint order_id FK, UK
        int rating
        varchar comment
        varchar owner_sub
        varchar owner_name
        varchar sentiment
        varchar category
        varchar summary
        datetime analyzed_at
        bigint version
    }
    products {
        bigint id PK
        varchar name UK
        varchar description
        varchar category
        decimal price
        decimal discounted_price
        int stock_quantity
        boolean active
        bigint version
    }
    allergens {
        bigint id PK
        varchar code UK
        varchar name UK
    }
    product_allergens {
        bigint product_id PK, FK
        bigint allergen_id PK, FK
    }
    knowledge_documents {
        bigint id PK
        varchar code UK
        varchar title UK
        varchar document_type
        varchar access_level
        text content
    }
```

`created_at` / `updated_at` sütunlarının bir kısmı sadelik için gösterilmemiştir. `product_allergens` yalnız ara
tablodur; karşılığı olan Java entity'si yoktur.

## Kimlik servisi: `restoran_kimlik`

```mermaid
erDiagram
    users ||--o{ user_roles : "user_id"
    roles ||--o{ user_roles : "role_id"
    roles ||--o{ role_permissions : "role_id"
    permissions ||--o{ role_permissions : "permission_id"

    users {
        bigint id PK
        varchar public_id UK
        varchar account_type
        varchar username UK
        varchar password_hash
        varchar full_name
        boolean enabled
    }
    roles {
        bigint id PK
        varchar name UK
        varchar description
        boolean system_role
    }
    permissions {
        bigint id PK
        varchar name UK
        varchar description
    }
    user_roles {
        bigint user_id PK, FK
        bigint role_id PK, FK
    }
    role_permissions {
        bigint role_id PK, FK
        bigint permission_id PK, FK
    }
```

## İlişkiler (ana API)

| İlişki | Tür | Sahip taraf (FK) | Yön | Fetch | Cascade / orphanRemoval | Neden |
|---|---|---|---|---|---|---|
| `OrderReview.order` | `@OneToOne` | `OrderReview` (`order_id`, UNIQUE) | tek | LAZY | yok | Sipariş başına bir yorum. Ters `@OneToOne(mappedBy)` LAZY çalışmayıp N+1 üreteceği için yok |
| `Product.allergens` ↔ `Allergen.products` | `@ManyToMany` | `Product` (`@JoinTable product_allergens`) | çift | LAZY | yok | Alerjen bağımsız tanım; ürünle birlikte silinmez |
| `CustomerOrder.items` ↔ `OrderItem.order` | `@OneToMany` / `@ManyToOne` | `OrderItem` (`order_id`) | çift | LAZY | `ALL` / evet | Kalem siparişsiz var olamaz |
| `Bill.orders` ↔ `CustomerOrder.bill` | `@OneToMany` / `@ManyToOne` | `CustomerOrder` (`bill_id`) | çift | LAZY | yok | Sipariş kendi iş kurallarıyla (stok iadesi) silinir |
| `Bill.payments` ↔ `Payment.bill` | `@OneToMany` / `@ManyToOne` | `Payment` (`bill_id`) | çift | LAZY | yok | Ödeme mali kayıttır |
| `CustomerOrder.table` | `@ManyToOne` | `CustomerOrder` (`table_id`) | tek | LAZY | yok | Masadan sipariş listesine gerek yok |
| `Bill.table` | `@ManyToOne` | `Bill` (`table_id`) | tek | LAZY | yok | Aynı |
| `OrderItem.product` | `@ManyToOne` | `OrderItem` (`product_id`) | tek | LAZY | yok | Ürün geçmiş kalemlerden bağımsız yaşar |

Çift yönlü ilişkilerde iki taraf yardımcı metotlarla birlikte güncellenir: `Product.addAllergen/removeAllergen`,
`CustomerOrder.addItem/removeItem/clearItems`, `Bill.addOrder/removeOrder/addPayment/removePayment`. Koleksiyon
getter'ları (sipariş ve adisyonda) salt okunurdur.

Kimlik servisinde `UserAccount.roles` ve `Role.permissions` tek yönlü `@ManyToMany`'dir ve EAGER yüklenir: token
üretiminde her zaman gerekirler ve küçük kümelerdir.

## Silmede ne silinir, ne korunur

| İşlem | Silinen | Korunan / engellenen |
|---|---|---|
| Sipariş silme (yalnız `CONFIRMED`) | sipariş, kalemleri; adisyon boş ve ödemesizse adisyon | ürünler (stok iade edilir), masa |
| Üründen alerjen çıkarma | yalnız `product_allergens` satırı | ürün ve alerjen |
| Alerjen silme | alerjen ve ara tablo satırları | ürünler |
| Ürün silme | ürün ve ara tablo satırları | alerjenler; geçmiş siparişte kullanılan ürün silinemez (409), `active=false` yapılır |
| Masa silme | masa ve kimlik servisindeki masa hesabı | adisyon geçmişi olan masa silinemez (409) |
| Yorum silme | yalnız yorum | sipariş; yorumu olan sipariş silinemez (409) |
| Kullanıcı silme (kimlik) | kullanıcı ve `user_roles` satırları | roller; ana API'deki `sub` + ad kopyaları kalır |
| Rol silme (kimlik) | rol ve `role_permissions` satırları | yetkiler; kullanıcıya atanmış veya sistem rolü silinemez |

## Liste ve detay sorgularının yükledikleri

`spring.jpa.open-in-view=false`: gereken ilişkiler transaction içinde yüklenip DTO'ya çevrilir; entity JSON'a
verilmez (döngü ve kapalı oturum hatası olmaz).

| Uç | Repository | Yüklenen ilişkiler |
|---|---|---|
| Sipariş listesi, detayı; mutfak listesi, detayı | `OrderRepositoryImpl.search` / `findDetailedById` | tek sorguda `JOIN FETCH` table, bill, items, items.product |
| Adisyon listesi, detayı | `BillRepositoryImpl.search` / `findDetailedById` | 3 sorgu: table + orders; siparişlerin items + product'ı; payments (adisyon sayısından bağımsız; iki `List` aynı sorguda çekilmez) |
| Adisyonun ödemeleri | `PaymentRepositoryImpl.findByBillId` | yalnız ödemeler |
| Ürün ve menü listesi/detayı | `ProductRepositoryImpl` | `LEFT JOIN FETCH allergens` |
| Alerjen listesi/detayı | `AllergenRepositoryImpl.findAll` / `findById` | ilişki yok (silmede `findByIdWithProducts`) |
| Yorum listesi, detayı | `OrderReviewRepositoryImpl` | `JOIN FETCH` order, order.table, order.bill (kalemler yüklenmez) |
| Masa, belge listesi/detayı | ilgili repository | ilişki yok |

Liste kısıtları (garson: kendi siparişi veya masası; müşteri: kendi masasının açık adisyonu) JPQL `WHERE`
koşuluna eklenir, bellekte süzülmez.

## Servisler arası mantıksal bağ

`users.public_id` (UUID, değişmez) token'ın `sub` alanıdır. Ana API bunu `restaurant_tables.waiter_sub`,
`restaurant_tables.customer_sub`, `orders.owner_sub`, `order_reviews.owner_sub`, `bills.closed_by_sub` ve
`payments.received_by_sub` sütunlarında saklar. Veritabanları ayrı olduğundan bunlar FK değildir; yanlarındaki
`*_name` sütunları yalnız görüntüleme kopyasıdır.
