package com.restoran.pos.controller;

import com.restoran.pos.dto.allergen.AllergenCreateRequest;
import com.restoran.pos.dto.allergen.AllergenPatchRequest;
import com.restoran.pos.dto.allergen.AllergenResponse;
import com.restoran.pos.dto.allergen.AllergenUpdateRequest;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.service.AllergenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api/allergens")
@Tag(name = "Alerjenler", description = "Tanımlı alerjenler. Okuma: MENU_READ, ekleme/güncelleme: PRODUCT_WRITE, "
        + "silme: PRODUCT_DELETE")
public class AllergenController {

    private final AllergenService allergenService;

    public AllergenController(AllergenService allergenService) {
        this.allergenService = allergenService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Operation(summary = "Alerjenleri listele")
    public List<AllergenResponse> findAll() {
        return allergenService.findAll();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.MENU_READ + "')")
    @Operation(summary = "Kimliğe göre alerjen getir")
    public AllergenResponse findById(@PathVariable Long id) {
        return allergenService.findById(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Operation(summary = "Yeni alerjen oluştur")
    public ResponseEntity<AllergenResponse> create(@Valid @RequestBody AllergenCreateRequest request) {
        AllergenResponse created = allergenService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Operation(summary = "Alerjeni tam güncelle (PUT)")
    public AllergenResponse update(@PathVariable Long id, @Valid @RequestBody AllergenUpdateRequest request) {
        return allergenService.update(id, request);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_WRITE + "')")
    @Operation(summary = "Alerjeni kısmi güncelle (PATCH)")
    public AllergenResponse patch(@PathVariable Long id, @Valid @RequestBody AllergenPatchRequest request) {
        return allergenService.patch(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.PRODUCT_DELETE + "')")
    @Operation(summary = "Alerjeni sil", description = "Ürün bağlantıları kaldırılır; ürünler korunur.")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        allergenService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
