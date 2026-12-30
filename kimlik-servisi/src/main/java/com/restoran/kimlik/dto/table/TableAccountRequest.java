package com.restoran.kimlik.dto.table;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

@Schema(description = "Masa hesabının bağlı olduğu masa numarası")
public record TableAccountRequest(
        @Schema(example = "7")
        @NotNull(message = "Masa numarası zorunludur")
        @Min(value = 1, message = "Masa numarası en az 1 olmalıdır")
        @Max(value = 9999, message = "Masa numarası en fazla 9999 olabilir")
        Integer tableNumber) {
}
