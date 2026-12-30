package com.restoran.kimlik.exception;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

/** Tüm hata yanıtlarında kullanılan ortak JSON hata modeli (ana API ile aynı biçim). */
@Schema(description = "Ortak hata modeli")
@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record ApiError(
        @Schema(description = "Hatanın oluştuğu an (UTC)", example = "2026-11-06T10:15:30Z") Instant timestamp,
        @Schema(example = "400") int status,
        @Schema(example = "Bad Request") String error,
        String message,
        @Schema(example = "/api/users") String path,
        @Schema(description = "X-Request-Id ile aynı değer") String requestId,
        List<FieldError> fieldErrors,
        List<String> details) {

    public record FieldError(String field, String message) {
    }
}
