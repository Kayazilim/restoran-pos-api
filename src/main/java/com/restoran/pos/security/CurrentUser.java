package com.restoran.pos.security;

import java.util.Set;

/**
 * Doğrulanmış JWT'den üretilen, servis katmanına aktarılan kimlik özeti (controller'larda principal).
 *
 * @param sub     kimlik servisindeki değişmez kullanıcı kimliği (UUID)
 * @param tableId yalnızca masaya bağlı müşteri hesaplarında dolu olur
 */
public record CurrentUser(String sub,
                          String username,
                          String fullName,
                          Set<String> roles,
                          Set<String> permissions,
                          Long tableId) {

    public CurrentUser {
        roles = Set.copyOf(roles);
        permissions = Set.copyOf(permissions);
    }

    public boolean isTableBound() {
        return tableId != null;
    }

    public boolean hasPermission(String permission) {
        return permissions.contains(permission);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }
}
