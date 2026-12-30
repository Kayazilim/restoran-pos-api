package com.restoran.pos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Menüdeki ürün. Fiyat ve stok yalnızca YÖNETİCİ tarafından değiştirilir; sipariş onaylandığında stok,
 * ürün satırı kilitlenerek (SELECT ... FOR UPDATE) sistem tarafından düşürülür.
 */
@Entity
@Table(name = "products")
public class Product {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "name", nullable = false, unique = true, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "category", nullable = false, length = 50)
    private String category;

    @Column(name = "price", nullable = false, precision = 10, scale = 2)
    private BigDecimal price;

    @Column(name = "stock_quantity", nullable = false)
    private Integer stockQuantity;

    /** İndirimli fiyat; yoksa null. Doluysa 0'dan büyük ve {@code price}'tan küçüktür. */
    @Column(name = "discounted_price", precision = 10, scale = 2)
    private BigDecimal discountedPrice;

    /** Çoktan çoğa ilişkinin sahip tarafı (product_allergens ara tablosu; ara entity ve cascade yok). */
    @ManyToMany
    @JoinTable(name = "product_allergens",
            joinColumns = @JoinColumn(name = "product_id"),
            inverseJoinColumns = @JoinColumn(name = "allergen_id"))
    private Set<Allergen> allergens = new LinkedHashSet<>();

    @Column(name = "active", nullable = false)
    private boolean active;

    /** İyimser kilit: aynı ürünü eşzamanlı güncelleyen işlemlerden birinin değişikliğinin kaybolmasını önler. */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Product() {
        // JPA için gerekli
    }

    public Product(String name, String description, String category, BigDecimal price,
                   Integer stockQuantity, boolean active) {
        this.name = name;
        this.description = description;
        this.category = category;
        this.price = price;
        this.stockQuantity = stockQuantity;
        this.active = active;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    /** Ürün menüde aktif ve stokta en az bir adet varsa sipariş verilebilir. */
    public boolean isAvailable() {
        return active && stockQuantity != null && stockQuantity > 0;
    }

    public Long getId() {
        return id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public Integer getStockQuantity() {
        return stockQuantity;
    }

    public void setStockQuantity(Integer stockQuantity) {
        this.stockQuantity = stockQuantity;
    }

    public BigDecimal getDiscountedPrice() {
        return discountedPrice;
    }

    public void setDiscountedPrice(BigDecimal discountedPrice) {
        this.discountedPrice = discountedPrice;
    }

    /** Satışta geçerli birim fiyat: indirim varsa indirimli fiyat, yoksa liste fiyatı. */
    public BigDecimal getEffectivePrice() {
        return discountedPrice != null ? discountedPrice : price;
    }

    public Set<Allergen> getAllergens() {
        return Collections.unmodifiableSet(allergens);
    }

    public void addAllergen(Allergen allergen) {
        if (allergens.add(allergen)) {
            allergen.linkProduct(this);
        }
    }

    public void removeAllergen(Allergen allergen) {
        if (allergens.remove(allergen)) {
            allergen.unlinkProduct(this);
        }
    }

    /** Yalnızca farkı uygular: değişmeyen ilişkiler (ve ürün sürümü) olduğu gibi kalır. */
    public void replaceAllergens(Collection<Allergen> newAllergens) {
        List.copyOf(allergens).stream()
                .filter(current -> !newAllergens.contains(current))
                .forEach(this::removeAllergen);
        newAllergens.forEach(this::addAllergen);
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Long getVersion() {
        return version;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    /** Kimliğe göre eşitlik; henüz kaydedilmemiş nesne yalnızca kendisine eşittir. */
    @Override
    public boolean equals(Object other) {
        return this == other || (other instanceof Product product && id != null && id.equals(product.getId()));
    }

    /** Sabit: kimlik persist sırasında atansa da nesne Set içinde kaybolmaz. */
    @Override
    public int hashCode() {
        return Product.class.hashCode();
    }
}
