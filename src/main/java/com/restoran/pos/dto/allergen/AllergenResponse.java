package com.restoran.pos.dto.allergen;

import com.restoran.pos.entity.Allergen;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Tanımlı alerjen")
public record AllergenResponse(
        @Schema(example = "1") Long id,
        @Schema(example = "GLUTEN") String code,
        @Schema(example = "gluten") String name,
        Instant createdAt,
        Instant updatedAt) {

    public static AllergenResponse from(Allergen allergen) {
        return new AllergenResponse(allergen.getId(), allergen.getCode(), allergen.getName(),
                allergen.getCreatedAt(), allergen.getUpdatedAt());
    }
}
