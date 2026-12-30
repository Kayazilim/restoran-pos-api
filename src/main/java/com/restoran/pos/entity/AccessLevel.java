package com.restoran.pos.entity;

import com.restoran.pos.security.SystemRoles;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;

/**
 * Bilgi belgesinin erişim düzeyi. İzinli düzeyler yalnızca sunucuda, doğrulanmış rollerden hesaplanır.
 */
public enum AccessLevel {

    GENEL,
    PERSONEL,
    YONETIM;

    private static final Set<String> STAFF_ROLES =
            Set.of(SystemRoles.GARSON, SystemRoles.KASIYER, SystemRoles.MUTFAK, SystemRoles.YONETICI);

    public static Set<AccessLevel> allowedFor(Set<String> roles) {
        EnumSet<AccessLevel> levels = EnumSet.of(GENEL);
        if (roles.stream().anyMatch(STAFF_ROLES::contains)) {
            levels.add(PERSONEL);
        }
        if (roles.contains(SystemRoles.YONETICI)) {
            levels.add(YONETIM);
        }
        return Collections.unmodifiableSet(levels);
    }
}
