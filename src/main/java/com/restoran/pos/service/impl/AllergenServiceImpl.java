package com.restoran.pos.service.impl;

import org.springframework.security.access.prepost.PreAuthorize;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.dto.allergen.AllergenCreateRequest;
import com.restoran.pos.dto.allergen.AllergenPatchRequest;
import com.restoran.pos.dto.allergen.AllergenResponse;
import com.restoran.pos.dto.allergen.AllergenUpdateRequest;
import com.restoran.pos.entity.Allergen;
import com.restoran.pos.entity.Product;
import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.repository.AllergenRepository;
import com.restoran.pos.service.AllergenService;
import com.restoran.pos.util.AllergenNames;
import com.restoran.pos.util.PatchGuard;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AllergenServiceImpl implements AllergenService {

    private final AllergenRepository allergenRepository;

    public AllergenServiceImpl(AllergenRepository allergenRepository) {
        this.allergenRepository = allergenRepository;
    }

    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<AllergenResponse> findAll() {
        return allergenRepository.findAll().stream().map(AllergenResponse::from).toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public AllergenResponse findById(Long id) {
        return AllergenResponse.from(getAllergen(id));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public AllergenResponse create(AllergenCreateRequest request) {
        String name = AllergenNames.normalize(request.name());
        ensureUnique(request.code(), name, null);
        return AllergenResponse.from(allergenRepository.save(new Allergen(request.code(), name)));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public AllergenResponse update(Long id, AllergenUpdateRequest request) {
        return apply(getAllergen(id), request.code(), AllergenNames.normalize(request.name()));
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Override
    @Transactional
    public AllergenResponse patch(Long id, AllergenPatchRequest request) {
        PatchGuard.ensureIdUnchanged(id, request.id());
        Allergen allergen = getAllergen(id);
        return apply(allergen,
                request.code() != null ? request.code() : allergen.getCode(),
                request.name() != null ? AllergenNames.normalize(request.name()) : allergen.getName());
    }

    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_DELETE + "')")
    @Override
    @Transactional
    public void delete(Long id) {
        Allergen allergen = allergenRepository.findByIdWithProducts(id)
                .orElseThrow(() -> ResourceNotFoundException.of("Alerjen", id));
        // İlişkinin sahibi ürün olduğundan bağlantılar ürün tarafından kaldırılır.
        for (Product product : List.copyOf(allergen.getProducts())) {
            product.removeAllergen(allergen);
        }
        allergenRepository.delete(allergen);
    }

    private AllergenResponse apply(Allergen allergen, String code, String name) {
        ensureUnique(code, name, allergen.getId());
        allergen.setCode(code);
        allergen.setName(name);
        return AllergenResponse.from(allergenRepository.update(allergen));
    }

    private void ensureUnique(String code, String name, Long excludeId) {
        if (allergenRepository.existsByCode(code, excludeId)) {
            throw new ConflictException("Bu kodda bir alerjen zaten var: " + code);
        }
        if (allergenRepository.existsByName(name, excludeId)) {
            throw new ConflictException("Bu isimde bir alerjen zaten var: " + name);
        }
    }

    private Allergen getAllergen(Long id) {
        return allergenRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Alerjen", id));
    }
}
