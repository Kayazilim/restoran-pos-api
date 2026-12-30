package com.restoran.pos.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;

/**
 * Bir siparişe müşterisinin yazdığı yorum (sipariş başına en fazla bir tane; {@code order_id} UNIQUE).
 * <p>
 * İlişki bilerek TEK YÖNLÜDÜR: {@link CustomerOrder} üzerinde ters {@code @OneToOne} alanı yoktur. Ters taraftaki
 * {@code @OneToOne(mappedBy)} LAZY çalışmaz (Hibernate yorumun var olup olmadığını bilmek için her siparişte ek
 * sorgu çalıştırır) ve sipariş listelerinde N+1 üretir. Yorum gerektiğinde siparişin kimliğiyle sorgulanır.
 * <p>
 * Yorum metni veya puan değişirse eski analiz alanları temizlenir.
 */
@Entity
@Table(name = "order_reviews")
public class OrderReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "order_id", unique = true, nullable = false)
    private CustomerOrder order;

    @Column(name = "rating", nullable = false)
    private Integer rating;

    @Column(name = "comment", nullable = false, length = 1000)
    private String comment;

    /** Yorumu yazanın token'daki kimliği; istekten alınmaz ve sonradan değiştirilemez. */
    @Column(name = "owner_sub", nullable = false, updatable = false, length = 36)
    private String ownerSub;

    @Column(name = "owner_name", nullable = false, updatable = false, length = 100)
    private String ownerName;

    @Enumerated(EnumType.STRING)
    @Column(name = "sentiment", length = 20)
    private ReviewSentiment sentiment;

    @Enumerated(EnumType.STRING)
    @Column(name = "category", length = 20)
    private ReviewCategory category;

    @Column(name = "summary", length = 200)
    private String summary;

    @Column(name = "analyzed_at")
    private Instant analyzedAt;

    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected OrderReview() {
        // JPA için gerekli
    }

    public OrderReview(CustomerOrder order, int rating, String comment, String ownerSub, String ownerName) {
        this.order = order;
        this.rating = rating;
        this.comment = comment;
        this.ownerSub = ownerSub;
        this.ownerName = ownerName;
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

    /** Puanı ve metni değiştirir; gerçekten değişen bir şey varsa analiz geçersiz olduğundan temizlenir. */
    public void revise(int newRating, String newComment) {
        if (rating == newRating && comment.equals(newComment)) {
            return;
        }
        rating = newRating;
        comment = newComment;
        sentiment = null;
        category = null;
        summary = null;
        analyzedAt = null;
    }

    public void applyAnalysis(ReviewSentiment newSentiment, ReviewCategory newCategory, String newSummary,
                              Instant at) {
        sentiment = newSentiment;
        category = newCategory;
        summary = newSummary;
        analyzedAt = at;
    }

    public Long getId() {
        return id;
    }

    public CustomerOrder getOrder() {
        return order;
    }

    public Integer getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }

    public String getOwnerSub() {
        return ownerSub;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public ReviewSentiment getSentiment() {
        return sentiment;
    }

    public ReviewCategory getCategory() {
        return category;
    }

    public String getSummary() {
        return summary;
    }

    public Instant getAnalyzedAt() {
        return analyzedAt;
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
}
