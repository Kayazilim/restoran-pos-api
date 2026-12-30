package com.restoran.kimlik.dto.user;

import com.restoran.kimlik.entity.AccountType;
import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "Kullanıcı hesabı (parola hash'i hiçbir zaman döndürülmez)")
public record UserResponse(
        @Schema(example = "2") Long id,
        @Schema(description = "Token'daki kalıcı kimlik") String sub,
        @Schema(example = "garson1") String username,
        @Schema(example = "Ahmet Garson") String fullName,
        boolean enabled,
        List<String> roles,
        AccountType accountType,
        Instant createdAt,
        Instant updatedAt) {

    public static UserResponse from(UserAccount user) {
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        return new UserResponse(user.getId(), user.getPublicId(), user.getUsername(), user.getFullName(),
                user.isEnabled(), roles, user.getAccountType(), user.getCreatedAt(), user.getUpdatedAt());
    }
}
