package com.restoran.pos.security;

import com.restoran.pos.entity.RestaurantTable;
import com.restoran.pos.repository.RestaurantTableRepository;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Doğrulanmış JWT'yi {@link CurrentUser} principal'ına çevirir. Beklenen claim'ler eksik veya yanlış türdeyse
 * istek 401 ile reddedilir. Müşterinin masası token'dan değil veritabanından (customer_sub) bulunur.
 */
@Component
public class JwtCurrentUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final RestaurantTableRepository tableRepository;

    public JwtCurrentUserConverter(RestaurantTableRepository tableRepository) {
        this.tableRepository = tableRepository;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String sub = requireText(jwt, "sub");
        String username = requireText(jwt, "preferred_username");
        String fullName = requireText(jwt, "name");
        Set<String> roles = requireRoles(jwt);
        if (!(jwt.getClaims().get("scope") instanceof String scope)) {
            throw invalid("scope");
        }
        Set<String> permissions = Arrays.stream(scope.split(" "))
                .filter(permission -> !permission.isBlank())
                // Rol önekli bir değer scope üzerinden rol kazandıramaz.
                .filter(permission -> !permission.startsWith("ROLE_"))
                .collect(Collectors.toSet());

        Long tableId = null;
        if (roles.contains(SystemRoles.MUSTERI)) {
            tableId = tableRepository.findByCustomerSub(sub)
                    .map(RestaurantTable::getId)
                    .orElseThrow(() -> new InvalidBearerTokenException("Hesaba bağlı masa yok"));
        }
        return new CurrentUserAuthentication(
                new CurrentUser(sub, username, fullName, roles, permissions, tableId), jwt);
    }

    private static String requireText(Jwt jwt, String claim) {
        if (jwt.getClaims().get(claim) instanceof String text && !text.isBlank()) {
            return text;
        }
        throw invalid(claim);
    }

    private static Set<String> requireRoles(Jwt jwt) {
        if (!(jwt.getClaims().get("roles") instanceof List<?> values)) {
            throw invalid("roles");
        }
        Set<String> roles = new HashSet<>();
        for (Object value : values) {
            if (!(value instanceof String role) || role.isBlank()) {
                throw invalid("roles");
            }
            roles.add(role);
        }
        return roles;
    }

    private static InvalidBearerTokenException invalid(String claim) {
        return new InvalidBearerTokenException("Eksik veya geçersiz claim: " + claim);
    }
}
