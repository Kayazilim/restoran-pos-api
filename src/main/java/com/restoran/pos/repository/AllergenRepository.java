package com.restoran.pos.repository;

import com.restoran.pos.entity.Allergen;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface AllergenRepository {

    Allergen save(Allergen allergen);

    /** Yalnızca alerjen satırı yüklenir (ürünler yüklenmez). */
    Optional<Allergen> findById(Long id);

    /** Alerjen, bağlı ürünleri ve o ürünlerin alerjenleri birlikte (LEFT JOIN FETCH) yüklenir. */
    Optional<Allergen> findByIdWithProducts(Long id);

    /** Yalnızca alerjen satırları yüklenir. */
    List<Allergen> findAll();

    /** Yalnızca alerjen satırları yüklenir; adlar normalize edilmiş olmalıdır. */
    List<Allergen> findByNames(Collection<String> names);

    Allergen update(Allergen allergen);

    void delete(Allergen allergen);

    boolean existsByName(String name, Long excludeId);

    boolean existsByCode(String code, Long excludeId);
}
