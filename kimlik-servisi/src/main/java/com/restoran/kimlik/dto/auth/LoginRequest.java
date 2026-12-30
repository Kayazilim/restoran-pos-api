package com.restoran.kimlik.dto.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "Giriş isteği")
public record LoginRequest(
        @Schema(example = "yonetici")
        @NotBlank(message = "Kullanıcı adı boş olamaz")
        @Size(max = 50, message = "Kullanıcı adı en fazla 50 karakter olabilir")
        String username,

        @Schema(example = "Yonetici123!")
        @NotBlank(message = "Parola boş olamaz")
        @Size(max = 100, message = "Parola en fazla 100 karakter olabilir")
        String password) {

    /** Parola hiçbir günlüğe düşmesin. */
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + "]";
    }
}
