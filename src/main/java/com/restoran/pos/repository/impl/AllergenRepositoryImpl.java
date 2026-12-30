package com.restoran.pos.repository.impl;

import com.restoran.pos.entity.Allergen;
import com.restoran.pos.repository.AllergenRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public class AllergenRepositoryImpl implements AllergenRepository {

    private final EntityManager entityManager;

    public AllergenRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    @Override
    public Allergen save(Allergen allergen) {
        entityManager.persist(allergen);
        return allergen;
    }

    @Override
    public Optional<Allergen> findById(Long id) {
        return Optional.ofNullable(entityManager.find(Allergen.class, id));
    }

    @Override
    public Optional<Allergen> findByIdWithProducts(Long id) {
        return entityManager.createQuery("SELECT DISTINCT a FROM Allergen a LEFT JOIN FETCH a.products p "
                        + "LEFT JOIN FETCH p.allergens WHERE a.id = :id", Allergen.class)
                .setParameter("id", id)
                .getResultList().stream().findFirst();
    }

    @Override
    public List<Allergen> findAll() {
        return entityManager.createQuery("SELECT a FROM Allergen a ORDER BY a.id", Allergen.class)
                .getResultList();
    }

    @Override
    public List<Allergen> findByNames(Collection<String> names) {
        if (names.isEmpty()) {
            return List.of();
        }
        return entityManager.createQuery("SELECT a FROM Allergen a WHERE a.name IN :names", Allergen.class)
                .setParameter("names", names)
                .getResultList();
    }

    @Override
    public Allergen update(Allergen allergen) {
        Allergen merged = entityManager.merge(allergen);
        entityManager.flush();
        return merged;
    }

    @Override
    public void delete(Allergen allergen) {
        entityManager.remove(allergen);
        entityManager.flush();
    }

    @Override
    public boolean existsByName(String name, Long excludeId) {
        return exists("name", name, excludeId);
    }

    @Override
    public boolean existsByCode(String code, Long excludeId) {
        return exists("code", code, excludeId);
    }

    /** {@code field} yalnızca bu sınıftaki sabitlerden gelir; değerler parametre olarak bağlanır. */
    private boolean exists(String field, String value, Long excludeId) {
        String jpql = "SELECT COUNT(a) FROM Allergen a WHERE a." + field + " = :value"
                + (excludeId != null ? " AND a.id <> :excludeId" : "");
        TypedQuery<Long> query = entityManager.createQuery(jpql, Long.class).setParameter("value", value);
        if (excludeId != null) {
            query.setParameter("excludeId", excludeId);
        }
        return query.getSingleResult() > 0;
    }
}
