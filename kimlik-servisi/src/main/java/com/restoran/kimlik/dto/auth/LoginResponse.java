package com.restoran.kimlik.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record LoginResponse(
        String accessToken,
        @Schema(example = "Bearer") String tokenType,
        @Schema(description = "Token ömrü (saniye)", example = "900") long expiresIn,
        List<String> roles,
        @Schema(description = "Boşlukla ayrılmış izinler", example = "MENU_READ ORDER_READ") String scope) {
}
