package com.restoran.pos.repository.impl;

import com.restoran.pos.entity.BillStatus;
import com.restoran.pos.entity.CustomerOrder;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.repository.OrderSearchCriteria;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.TypedQuery;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Repository;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class OrderRepositoryImpl implements OrderRepository {

    private static final String LOCK_TIMEOUT_HINT = "jakarta.persistence.lock.timeout";

    /** Sipariş yanıtlarının okuduğu ilişkiler; tek koleksiyon (items) içerdiği için tek sorguda güvenlidir. */
    private static final String SELECT_DETAILED = "SELECT o FROM CustomerOrder o JOIN FETCH o.table t "
            + "JOIN FETCH o.bill b LEFT JOIN FETCH o.items i LEFT JOIN FETCH i.product";

    private final EntityManager entityManager;
    private final int lockTimeoutMs;

    public OrderRepositoryImpl(EntityManager entityManager,
                               @Value("${pos.concurrency.lock-timeout-ms}") int lockTimeoutMs) {
        this.entityManager = entityManager;
        this.lockTimeoutMs = lockTimeoutMs;
    }

    @Override
    public CustomerOrder save(CustomerOrder order) {
        entityManager.persist(order);
        // UNIQUE (idempotency_key) ihlali varsa hemen burada ortaya çıksın.
        entityManager.flush();
        return order;
    }

    @Override
    public Optional<CustomerOrder> findById(Long id) {
        return Optional.ofNullable(entityManager.find(CustomerOrder.class, id));
    }

    @Override
    public Optional<CustomerOrder> findDetailedById(Long id) {
        return entityManager.createQuery(SELECT_DETAILED + " WHERE o.id = :id ORDER BY i.id", CustomerOrder.class)
                .setParameter("id", id)
                .getResultList().stream()
                .findFirst();
    }

    @Override
    public Optional<CustomerOrder> findByIdForUpdate(Long id) {
        return Optional.ofNullable(entityManager.find(CustomerOrder.class, id,
                LockModeType.PESSIMISTIC_WRITE, Map.of(LOCK_TIMEOUT_HINT, lockTimeoutMs)));
    }

    @Override
    public Optional<CustomerOrder> findByIdempotencyKey(String idempotencyKey) {
        return entityManager.createQuery(
                        "SELECT o FROM CustomerOrder o WHERE o.idempotencyKey = :idempotencyKey", CustomerOrder.class)
                .setParameter("idempotencyKey", idempotencyKey)
                .getResultList().stream()
                .findFirst();
    }

    @Override
    public Optional<Long> findTableIdByOrderId(Long orderId) {
        return entityManager.createQuery("SELECT o.table.id FROM CustomerOrder o WHERE o.id = :orderId", Long.class)
                .setParameter("orderId", orderId)
                .getResultList().stream()
                .findFirst();
    }

    @Override
    public List<CustomerOrder> search(OrderSearchCriteria criteria) {
        StringBuilder jpql = new StringBuilder(SELECT_DETAILED).append(" WHERE 1 = 1");
        Map<String, Object> parameters = new LinkedHashMap<>();

        if (criteria.tableId() != null) {
            jpql.append(" AND t.id = :tableId");
            parameters.put("tableId", criteria.tableId());
        }
        if (criteria.visibleToSub() != null) {
            jpql.append(" AND (o.ownerSub = :sub OR t.waiterSub = :sub)");
            parameters.put("sub", criteria.visibleToSub());
        }
        if (criteria.statuses() != null && !criteria.statuses().isEmpty()) {
            jpql.append(" AND o.status IN :statuses");
            parameters.put("statuses", criteria.statuses());
        }
        if (criteria.onlyOpenBills()) {
            jpql.append(" AND b.status = :billStatus");
            parameters.put("billStatus", BillStatus.OPEN);
        }
        jpql.append(criteria.oldestFirst() ? " ORDER BY o.createdAt ASC, o.id ASC, i.id" : " ORDER BY o.createdAt DESC, o.id DESC, i.id");

        TypedQuery<CustomerOrder> query = entityManager.createQuery(jpql.toString(), CustomerOrder.class);
        parameters.forEach(query::setParameter);
        return query.getResultList();
    }

    @Override
    public CustomerOrder update(CustomerOrder order) {
        CustomerOrder merged = entityManager.merge(order);
        entityManager.flush();
        return merged;
    }

    @Override
    public void delete(CustomerOrder order) {
        // Sipariş kalemleri (order_items) CascadeType.ALL + orphanRemoval ile birlikte silinir.
        entityManager.remove(entityManager.contains(order) ? order : entityManager.merge(order));
        entityManager.flush();
    }

    @Override
    public long countByBillId(Long billId) {
        return entityManager.createQuery("SELECT COUNT(o) FROM CustomerOrder o WHERE o.bill.id = :billId", Long.class)
                .setParameter("billId", billId)
                .getSingleResult();
    }
}
