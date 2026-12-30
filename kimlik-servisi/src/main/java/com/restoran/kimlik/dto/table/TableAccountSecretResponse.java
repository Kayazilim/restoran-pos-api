package com.restoran.kimlik.dto.table;

import io.swagger.v3.oas.annotations.media.Schema;

public record TableAccountSecretResponse(
        String sub,
        @Schema(example = "masa-7") String username,
        @Schema(description = "QR anahtarı (parola). Yalnızca bu yanıtta gösterilir.") String secret) {

    @Override
    public String toString() {
        return "TableAccountSecretResponse[sub=" + sub + ", username=" + username + "]";
    }
}
