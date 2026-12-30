package com.restoran.pos;

import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.security.CurrentUserAuthentication;
import com.restoran.pos.security.JwtCurrentUserConverter;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.function.Supplier;

/** Servisleri HTTP olmadan çağıran testler için, verilen kullanıcının güvenlik bağlamını kurar. */
public class TestAuth {

    private final JwtCurrentUserConverter converter;

    TestAuth(JwtCurrentUserConverter converter) {
        this.converter = converter;
    }

    public CurrentUserAuthentication authentication(String username, TestJwt.Account account) {
        var claims = TestJwt.claims(username, account).build();
        Jwt jwt = Jwt.withTokenValue(TestJwt.sign(claims, TestJwt.KEY, "at+jwt"))
                .header("alg", "RS256")
                .claims(map -> map.putAll(claims.toJSONObject()))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(900))
                .build();
        return (CurrentUserAuthentication) converter.convert(jwt);
    }

    public CurrentUserAuthentication authentication(String username) {
        var claims = TestJwt.claims(username).build();
        return authentication(username, new TestJwt.Account(claims.getSubject(),
                (String) claims.getClaim("name"), firstRole(claims.getClaim("roles")), (String) claims.getClaim("scope")));
    }

    private static String firstRole(Object roles) {
        return (String) ((java.util.List<?>) roles).getFirst();
    }

    public static CurrentUser user(CurrentUserAuthentication authentication) {
        return authentication.getPrincipal();
    }

    /** İşi verilen kimlikle çalıştırır; iş parçacığının güvenlik bağlamı sonunda temizlenir. */
    public static <T> T runAs(CurrentUserAuthentication authentication, Supplier<T> action) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        try {
            return action.get();
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    public <T> T runAs(String username, Supplier<T> action) {
        return runAs(authentication(username), action);
    }
}
