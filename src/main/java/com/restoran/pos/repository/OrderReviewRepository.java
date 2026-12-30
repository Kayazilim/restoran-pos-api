package com.restoran.pos.repository;

import com.restoran.pos.entity.OrderReview;

import java.util.List;
import java.util.Optional;

/** Okuma metotları yorumu siparişi, masası ve adisyonuyla birlikte (JOIN FETCH) tek sorguda getirir. */
public interface OrderReviewRepository {

    OrderReview save(OrderReview review);

    Optional<OrderReview> findById(Long id);

    Optional<OrderReview> findByOrderId(Long orderId);

    boolean existsByOrderId(Long orderId);

    List<OrderReview> search(ReviewSearchCriteria criteria);

    /** Bekleyen değişiklikleri hemen yazar; dönen kayıtta güncel sürüm numarası bulunur. */
    OrderReview update(OrderReview review);

    void delete(OrderReview review);
}
