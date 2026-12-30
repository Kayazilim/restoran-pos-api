package com.restoran.kimlik;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.restoran.kimlik.security.RsaKeyProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthAndTokenTest extends KimlikTestSupport {

    private static final String ISSUER = "http://localhost:8081";

    @Autowired
    private RsaKeyProvider keys;

    @Test
    void successfulLoginReturnsSignedAccessToken() throws Exception {
        JsonNode response = login("yonetici", "Yonetici123!", 200);
        assertThat(response.get("tokenType").asString()).isEqualTo("Bearer");
        assertThat(response.get("expiresIn").asLong()).isEqualTo(900);
        assertThat(response.get("roles").get(0).asString()).isEqualTo("YONETICI");
        assertThat(response.get("scope").asString().split(" ")).contains("USER_READ", "REVIEW_ANALYZE")
                .doesNotContain("REVIEW_WRITE");

        SignedJWT jwt = SignedJWT.parse(response.get("accessToken").asString());
        assertThat(jwt.getHeader().getAlgorithm()).isEqualTo(JWSAlgorithm.RS256);
        assertThat(jwt.getHeader().getType().getType()).isEqualTo("at+jwt");
        assertThat(jwt.getHeader().getKeyID()).isEqualTo(keys.signingKey().getKeyID());
        JWTClaimsSet claims = jwt.getJWTClaimsSet();
        assertThat(claims.getIssuer()).isEqualTo(ISSUER);
        assertThat(claims.getAudience()).containsExactly("restoran-pos-api", "restoran-kimlik");
        assertThat(claims.getSubject()).isEqualTo("00000000-0000-4000-8000-000000000001");
        assertThat(claims.getStringClaim("preferred_username")).isEqualTo("yonetici");
        assertThat(claims.getStringClaim("name")).isEqualTo("Ayşe Yönetici");
        assertThat(claims.getStringListClaim("roles")).containsExactly("YONETICI");
        assertThat(claims.getNotBeforeTime()).isEqualTo(claims.getIssueTime());
        assertThat(claims.getExpirationTime().toInstant()).isEqualTo(claims.getIssueTime().toInstant().plusSeconds(900));
        assertThat(claims.getJWTID()).isNotBlank();
        assertThat(claims.getClaims().keySet()).noneMatch(name -> name.toLowerCase().contains("password"));
    }

    @Test
    void wrongPasswordUnknownUserAndDisabledAccountLookTheSame() throws Exception {
        for (String[] attempt : new String[][]{
                {"yonetici", "yanlis-parola"}, {"olmayan.kullanici", "Garson123!"}, {"pasif.garson", "Garson123!"}}) {
            JsonNode error = login(attempt[0], attempt[1], 401);
            assertThat(error.get("message").asString()).isEqualTo("Kullanıcı adı veya parola hatalı.");
            assertThat(error.has("accessToken")).isFalse();
            assertThat(error.get("requestId").asString()).isNotBlank();
        }
    }

    @Test
    void loginValidatesInput() throws Exception {
        assertThat(login("  ", "  ", 400).get("fieldErrors").size()).isEqualTo(2);
    }

    @Test
    void jwksExposesOnlyThePublicKey() throws Exception {
        JsonNode key = body(get("/auth/jwks").header(HttpHeaders.AUTHORIZATION, "Bearer bozuk"), 200)
                .get("keys").get(0);
        assertThat(key.get("kty").asString()).isEqualTo("RSA");
        assertThat(key.get("kid").asString()).isEqualTo(keys.signingKey().getKeyID());
        for (String secretPart : List.of("d", "p", "q", "dp", "dq", "qi")) {
            assertThat(key.has(secretPart)).as(secretPart).isFalse();
        }
    }

    @Test
    void missingTokenIs401AndInsufficientPermissionIs403() throws Exception {
        mvc.perform(get("/api/users").header("X-Request-Id", "test-istek-0001"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(header().string("X-Request-Id", "test-istek-0001"));
        String waiter = bearer("garson1", "Garson123!");
        body(as(get("/api/users"), waiter), 403);
        body(as(get("/api/roles"), waiter), 403);
        body(as(get("/actuator/metrics"), waiter), 403);
        body(as(get("/actuator/metrics"), bearer("yonetici", "Yonetici123!")), 200);
    }

    @Test
    void probesArePublicAndCorsAllowsConfiguredOrigin() throws Exception {
        body(get("/actuator/health/liveness"), 200);
        body(get("/actuator/health/readiness"), 200);
        body(get("/actuator/info"), 200);
        body(get("/v3/api-docs"), 200);
        mvc.perform(options("/api/users").header("Origin", "http://localhost:3000")
                        .header("Access-Control-Request-Method", "PATCH"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void forgedClaimsAndHeadersAreRejected() throws Exception {
        Instant now = Instant.now();
        body(as(get("/api/users"), token("at+jwt", ISSUER, "restoran-kimlik", now.plusSeconds(300))), 200);
        for (String invalid : List.of(
                token("at+jwt", ISSUER, "restoran-kimlik", now.minusSeconds(300)),
                token("at+jwt", ISSUER, "baska-servis", now.plusSeconds(300)),
                token("at+jwt", "http://sahte", "restoran-kimlik", now.plusSeconds(300)),
                token("JWT", ISSUER, "restoran-kimlik", now.plusSeconds(300)),
                token(null, ISSUER, "restoran-kimlik", now.plusSeconds(300)),
                token("at+jwt", ISSUER, "restoran-kimlik", null))) {
            mvc.perform(as(get("/api/users"), invalid))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        }
    }

    private String token(String type, String issuer, String audience, Instant expiresAt) throws Exception {
        JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(keys.signingKey().getKeyID());
        if (type != null) {
            header.type(new JOSEObjectType(type));
        }
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .issuer(issuer)
                .audience(audience)
                .subject("00000000-0000-4000-8000-000000000001")
                .issueTime(Date.from(Instant.now().minusSeconds(600)))
                .expirationTime(expiresAt == null ? null : Date.from(expiresAt))
                .claim("roles", List.of("YONETICI"))
                .claim("scope", "USER_READ")
                .build();
        SignedJWT jwt = new SignedJWT(header.build(), claims);
        jwt.sign(new RSASSASigner(keys.signingKey()));
        return "Bearer " + jwt.serialize();
    }
}
