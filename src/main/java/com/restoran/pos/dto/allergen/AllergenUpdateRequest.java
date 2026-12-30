package com.restoran.pos.dto.allergen;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "PUT ile alerjenin tam güncellenmesi")
public record AllergenUpdateRequest(
        @Schema(description = "Benzersiz kod (büyük harf, rakam, _)", example = "SUSAM")
        @NotNull(message = "Alerjen kodu zorunludur")
        @Pattern(regexp = "[A-Z][A-Z0-9_]{1,29}", message = "Kod 2-30 karakter olmalı; büyük harfle başlayıp yalnızca A-Z, 0-9 ve _ içermelidir")
        String code,

        @Schema(description = "Benzersiz ad", example = "susam")
        @NotNull(message = "Alerjen adı zorunludur")
        @Pattern(regexp = "\\s*\\p{L}[\\p{L}\\p{M}0-9 '()-]*", message = "Alerjen adı harfle başlamalı; yalnızca harf, rakam, boşluk, ', ( ) ve - içerebilir")
        @Size(max = 40, message = "Alerjen adı en fazla 40 karakter olabilir")
        String name) {
}
