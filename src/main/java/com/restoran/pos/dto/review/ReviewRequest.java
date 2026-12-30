package com.restoran.pos.dto.review;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "Yorum oluşturma (POST) ve tam güncelleme (PUT) gövdesi. Sahip bilgisi token'dan alınır.")
public record ReviewRequest(
        @Schema(example = "4")
        @NotNull(message = "Puan zorunludur")
        @Min(value = 1, message = "Puan en az 1 olabilir")
        @Max(value = 5, message = "Puan en fazla 5 olabilir")
        Integer rating,

        @Schema(example = "Köfte çok lezzetliydi, servis biraz yavaştı.")
        @NotNull(message = "Yorum zorunludur")
        @Size(min = 10, max = 1000, message = "Yorum 10-1000 karakter olmalıdır")
        String comment) {

    public ReviewRequest {
        comment = comment == null ? null : comment.strip();
    }
}
