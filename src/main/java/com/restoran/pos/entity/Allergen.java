package com.restoran.pos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Tanımlı alerjen. Ürünlerle çoktan çoğa ilişkinin ters (mappedBy) tarafıdır; ilişki yalnızca
 * {@link Product#addAllergen}/{@link Product#removeAllergen} üzerinden değiştirilir. Cascade yoktur.
 */
@Entity
@Table(name = "allergens")
public class Allergen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "code", nullable = false, unique = true, length = 30)
    private String code;

    /** Türkçe küçük harfe normalize edilmiş ad. */
    @Column(name = "name", nullable = false, unique = true, length = 40)
    private String name;

    @ManyToMany(mappedBy = "allergens")
    private Set<Product> products = new LinkedHashSet<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Allergen() {
        // JPA için gerekli
    }

    public Allergen(String code, String name) {
        this.code = code;
        this.name = name;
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

    /** Ters taraf; yalnızca {@link Product} tarafından güncellenir. */
    void linkProduct(Product product) {
        products.add(product);
    }

    void unlinkProduct(Product product) {
        products.remove(product);
    }

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public Set<Product> getProducts() {
        return Collections.unmodifiableSet(products);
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
        return this == other || (other instanceof Allergen allergen && id != null && id.equals(allergen.getId()));
    }

    /** Sabit: kimlik persist sırasında atansa da nesne Set içinde kaybolmaz. */
    @Override
    public int hashCode() {
        return Allergen.class.hashCode();
    }
}
