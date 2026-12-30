package com.restoran.kimlik.security;

import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.restoran.kimlik.entity.Permission;
import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** RS256 imzalı erişim token'ı üretir ve açık anahtarı JWKS olarak sunar. */
@Component
public class TokenIssuer {

    private final JwtEncoder encoder;
    private final RsaKeyProvider keyProvider;
    private final Clock clock;
    private final String issuer;
    private final List<String> audiences;
    private final Duration ttl;

    public TokenIssuer(RsaKeyProvider keyProvider,
                       Clock clock,
                       @Value("${kimlik.jwt.issuer}") String issuer,
                       @Value("${kimlik.jwt.issued-audiences}") List<String> audiences,
                       @Value("${kimlik.jwt.ttl-minutes}") long ttlMinutes) {
        if (ttlMinutes < 1) {
            throw new IllegalStateException("JWT_TTL_MINUTES en az 1 olmalıdır: " + ttlMinutes);
        }
        this.encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keyProvider.signingKey())));
        this.keyProvider = keyProvider;
        this.clock = clock;
        this.issuer = issuer;
        this.audiences = audiences.stream().map(String::trim).toList();
        this.ttl = Duration.ofMinutes(ttlMinutes);
    }

    public IssuedToken issue(UserAccount user) {
        List<String> roles = user.getRoles().stream().map(Role::getName).sorted().toList();
        String scope = user.getRoles().stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(Permission::getName)
                .distinct()
                .sorted()
                .collect(Collectors.joining(" "));
        Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
        JwsHeader header = JwsHeader.with(SignatureAlgorithm.RS256)
                .type(JwtAuthorities.TOKEN_TYPE)
                .keyId(keyProvider.signingKey().getKeyID())
                .build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .audience(audiences)
                .subject(user.getPublicId())
                .issuedAt(now)
                .notBefore(now)
                .expiresAt(now.plus(ttl))
                .id(UUID.randomUUID().toString())
                .claim("preferred_username", user.getUsername())
                .claim("name", user.getFullName())
                .claim(JwtAuthorities.ROLES_CLAIM, roles)
                .claim(JwtAuthorities.SCOPE_CLAIM, scope)
                .build();
        String value = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new IssuedToken(value, ttl.toSeconds(), roles, scope);
    }

    /** Yalnızca açık anahtar bileşenleri. */
    public Map<String, Object> publicJwks() {
        return new JWKSet(keyProvider.signingKey().toPublicJWK()).toJSONObject(true);
    }

    public record IssuedToken(String value, long expiresInSeconds, List<String> roles, String scope) {
    }
}
