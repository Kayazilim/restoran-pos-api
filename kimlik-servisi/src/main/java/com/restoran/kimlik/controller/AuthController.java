package com.restoran.kimlik.controller;

import com.restoran.kimlik.dto.auth.LoginRequest;
import com.restoran.kimlik.dto.auth.LoginResponse;
import com.restoran.kimlik.security.TokenIssuer;
import com.restoran.kimlik.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/auth")
@Tag(name = "Kimlik", description = "Giriş ve açık anahtar (JWKS)")
public class AuthController {

    private final AuthService authService;
    private final TokenIssuer tokenIssuer;

    public AuthController(AuthService authService, TokenIssuer tokenIssuer) {
        this.authService = authService;
        this.tokenIssuer = tokenIssuer;
    }

    @PostMapping("/login")
    @SecurityRequirements
    @Operation(summary = "Giriş yap ve erişim token'ı al")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(authService.login(request));
    }

    @GetMapping("/jwks")
    @SecurityRequirements
    @Operation(summary = "Token doğrulama için açık anahtar(lar)")
    public Map<String, Object> jwks() {
        return tokenIssuer.publicJwks();
    }
}
