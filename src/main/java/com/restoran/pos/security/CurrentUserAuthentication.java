package com.restoran.pos.security;

import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * JWT ile doğrulanmış istek. Principal {@link CurrentUser}'dır; ham token yalnızca kimlik servisine
 * iletmek (masa hesabı yönetimi) ve SSE bağlantı ömrünü sınırlamak için tutulur.
 */
public class CurrentUserAuthentication extends AbstractAuthenticationToken {

    private final transient CurrentUser currentUser;
    private final transient Jwt token;

    public CurrentUserAuthentication(CurrentUser currentUser, Jwt token) {
        super(authoritiesOf(currentUser));
        this.currentUser = currentUser;
        this.token = token;
        setAuthenticated(true);
    }

    /** Roller "ROLE_" önekiyle, yetkiler (scope) kendi adlarıyla authority olur. */
    private static Collection<GrantedAuthority> authoritiesOf(CurrentUser user) {
        List<GrantedAuthority> authorities = new ArrayList<>();
        user.roles().forEach(role -> authorities.add(new SimpleGrantedAuthority("ROLE_" + role)));
        user.permissions().forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission)));
        return authorities;
    }

    @Override
    public CurrentUser getPrincipal() {
        return currentUser;
    }

    @Override
    public Object getCredentials() {
        return token;
    }

    @Override
    public String getName() {
        return currentUser.sub();
    }

    public String getTokenValue() {
        return token.getTokenValue();
    }

    public Instant getExpiresAt() {
        return token.getExpiresAt();
    }
}
