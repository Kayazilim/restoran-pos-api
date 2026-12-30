package com.restoran.pos.service;

import com.restoran.pos.dto.allergen.AllergenCreateRequest;
import com.restoran.pos.dto.allergen.AllergenPatchRequest;
import com.restoran.pos.dto.allergen.AllergenResponse;
import com.restoran.pos.dto.allergen.AllergenUpdateRequest;

import java.util.List;

public interface AllergenService {

    List<AllergenResponse> findAll();

    AllergenResponse findById(Long id);

    AllergenResponse create(AllergenCreateRequest request);

    AllergenResponse update(Long id, AllergenUpdateRequest request);

    AllergenResponse patch(Long id, AllergenPatchRequest request);

    /** Alerjeni ve ara tablo satırlarını siler; ürünler korunur. */
    void delete(Long id);
}
