package com.restoran.pos.dto.review;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "PATCH ile kısmi güncelleme: yalnızca gönderilen alanlar (puan ve/veya yorum) değişir.")
public record ReviewPatchRequest(
        @Schema(description = "Birincil anahtar değiştirilemez; farklı bir id gönderilirse 400 döner.")
        @Positive(message = "id pozitif olmalıdır")
        Long id,

        @Schema(example = "5")
        @Min(value = 1, message = "Puan en az 1 olabilir")
        @Max(value = 5, message = "Puan en fazla 5 olabilir")
        Integer rating,

        @Schema(example = "Tatlı da harikaydı, tekrar geleceğiz.")
        @Size(min = 10, max = 1000, message = "Yorum 10-1000 karakter olmalıdır")
        String comment) {

    public ReviewPatchRequest {
        comment = comment == null ? null : comment.strip();
    }
}
