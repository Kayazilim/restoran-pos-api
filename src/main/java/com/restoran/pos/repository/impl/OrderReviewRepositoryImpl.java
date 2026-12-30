package com.restoran.pos.repository.impl;

import com.restoran.pos.entity.BillStatus;
import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.repository.OrderReviewRepository;
import com.restoran.pos.repository.ReviewSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class OrderReviewRepositoryImpl implements OrderReviewRepository {

    /** Yanıt ve erişim denetiminin ihtiyaç duyduğu sipariş, masa ve adisyon tek sorguda yüklenir. */
    private static final String SELECT = "SELECT r FROM OrderReview r JOIN FETCH r.order o "
            + "JOIN FETCH o.table t JOIN FETCH o.bill b";

    private final EntityManager entityManager;

    public OrderReviewRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public OrderReview save(OrderReview review) {
        entityManager.persist(review);
        // UNIQUE (order_id) ihlali varsa hemen burada ortaya çıksın.
        entityManager.flush();
        return review;
    }

    @Override
    public Optional<OrderReview> findById(Long id) {
        return entityManager.createQuery(SELECT + " WHERE r.id = :id", OrderReview.class)
                .setParameter("id", id)
                .getResultList().stream()
                .findFirst();
    }

    @Override
    public Optional<OrderReview> findByOrderId(Long orderId) {
        return entityManager.createQuery(SELECT + " WHERE o.id = :orderId", OrderReview.class)
                .setParameter("orderId", orderId)
                .getResultList().stream()
                .findFirst();
    }

    @Override
    public boolean existsByOrderId(Long orderId) {
        return entityManager.createQuery("SELECT COUNT(r) FROM OrderReview r WHERE r.order.id = :orderId", Long.class)
                .setParameter("orderId", orderId)
                .getSingleResult() > 0;
    }

    @Override
    public List<OrderReview> search(ReviewSearchCriteria criteria) {
        StringBuilder jpql = new StringBuilder(SELECT).append(" WHERE 1 = 1");
        Map<String, Object> parameters = new LinkedHashMap<>();
        if (criteria.rating() != null) {
            jpql.append(" AND r.rating = :rating");
            parameters.put("rating", criteria.rating());
        }
        if (criteria.sentiment() != null) {
            jpql.append(" AND r.sentiment = :sentiment");
            parameters.put("sentiment", criteria.sentiment());
        }
        if (criteria.ownerSub() != null) {
            jpql.append(" AND r.ownerSub = :ownerSub");
            parameters.put("ownerSub", criteria.ownerSub());
        }
        if (criteria.openTableId() != null) {
            jpql.append(" AND t.id = :tableId AND b.status = :billStatus");
            parameters.put("tableId", criteria.openTableId());
            parameters.put("billStatus", BillStatus.OPEN);
        }
        if (criteria.visibleToSub() != null) {
            jpql.append(" AND (o.ownerSub = :sub OR t.waiterSub = :sub)");
            parameters.put("sub", criteria.visibleToSub());
        }
        jpql.append(" ORDER BY r.createdAt DESC, r.id DESC");

        TypedQuery<OrderReview> query = entityManager.createQuery(jpql.toString(), OrderReview.class);
        parameters.forEach(query::setParameter);
        return query.getResultList();
    }

    @Override
    public OrderReview update(OrderReview review) {
        OrderReview merged = entityManager.merge(review);
        entityManager.flush();
        return merged;
    }

    @Override
    public void delete(OrderReview review) {
        entityManager.remove(entityManager.contains(review) ? review : entityManager.merge(review));
        entityManager.flush();
    }
}
