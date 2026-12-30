package com.restoran.pos.exception;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Alan bazlı hata")
public record ApiFieldError(
        @Schema(example = "discountedPrice") String field,
        @Schema(example = "İndirimli fiyat fiyattan küçük olmalıdır") String message) {
}
