package com.restoran.pos;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpServer;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Testte üretilen RSA anahtarıyla gerçekten imzalanmış token'lar ve açık anahtarı sunan yerel JWKS sunucusu.
 * Claim'ler kimlik servisinin sözleşmesiyle aynıdır.
 */
public final class TestJwt {

    public static final String ISSUER = "http://localhost:8081";
    public static final String AUDIENCE = "restoran-pos-api";
    public static final RSAKey KEY = newKey();
    public static final String JWKS_URI = startJwksServer();

    private static final String CUSTOMER_SCOPE = "MENU_READ TABLE_READ ORDER_READ ORDER_WRITE BILL_READ "
            + "ASSISTANT_USE REVIEW_READ REVIEW_WRITE REVIEW_DELETE";

    private static final Map<String, Account> ACCOUNTS = Map.of(
            TestUsers.ADMIN, new Account(sub(1), "Ayşe Yönetici", "YONETICI",
                    "MENU_READ PRODUCT_READ PRODUCT_WRITE PRODUCT_DELETE TABLE_READ TABLE_WRITE TABLE_DELETE "
                            + "ORDER_READ BILL_READ USER_READ USER_WRITE USER_DELETE ROLES_READ ROLES_WRITE "
                            + "ROLES_DELETE REPORT_READ KNOWLEDGE_READ KNOWLEDGE_WRITE KNOWLEDGE_DELETE "
                            + "ASSISTANT_USE ACTUATOR_READ ALL_TABLES_ACCESS REVIEW_READ REVIEW_DELETE REVIEW_ANALYZE"),
            TestUsers.WAITER_1, waiter(2, "Ahmet Garson"),
            TestUsers.WAITER_2, waiter(3, "Elif Garson"),
            TestUsers.CASHIER, new Account(sub(4), "Mehmet Kasiyer", "KASIYER",
                    "MENU_READ TABLE_READ ORDER_READ BILL_READ BILL_WRITE ALL_TABLES_ACCESS ASSISTANT_USE REVIEW_READ"),
            TestUsers.KITCHEN, new Account(sub(5), "Fatma Mutfak", "MUTFAK",
                    "MENU_READ KITCHEN_READ KITCHEN_WRITE ASSISTANT_USE"),
            TestUsers.TABLE_1, customer(sub(101), 1),
            TestUsers.TABLE_2, customer(sub(102), 2));

    private TestJwt() {
    }

    public static String sub(int number) {
        return "00000000-0000-4000-8000-%012d".formatted(number);
    }

    public static Account customer(String sub, int tableNumber) {
        return new Account(sub, "Masa " + tableNumber + " müşterisi", "MUSTERI", CUSTOMER_SCOPE);
    }

    private static Account waiter(int number, String name) {
        return new Account(sub(number), name, "GARSON",
                "MENU_READ TABLE_READ ORDER_READ ORDER_WRITE ORDER_DELETE BILL_READ ASSISTANT_USE REVIEW_READ");
    }

    public static JWTClaimsSet.Builder claims(String username, Account account) {
        Instant now = Instant.now();
        return new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .audience(List.of(AUDIENCE, "restoran-kimlik"))
                .subject(account.sub())
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(900)))
                .jwtID(UUID.randomUUID().toString())
                .claim("preferred_username", username)
                .claim("name", account.fullName())
                .claim("roles", List.of(account.role()))
                .claim("scope", account.scope());
    }

    public static JWTClaimsSet.Builder claims(String username) {
        return claims(username, ACCOUNTS.get(username));
    }

    public static String sign(JWTClaimsSet claims, RSAKey key, String type) {
        try {
            JWSHeader.Builder header = new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY.getKeyID());
            if (type != null) {
                header.type(new JOSEObjectType(type));
            }
            SignedJWT jwt = new SignedJWT(header.build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String token(String username) {
        return token(username, claims -> { });
    }

    public static String token(String username, Consumer<JWTClaimsSet.Builder> customizer) {
        JWTClaimsSet.Builder builder = claims(username);
        customizer.accept(builder);
        return sign(builder.build(), KEY, "at+jwt");
    }

    public static RequestPostProcessor bearer(String username) {
        return bearerToken(token(username));
    }

    public static RequestPostProcessor bearerToken(String token) {
        return request -> {
            request.addHeader(HttpHeaders.AUTHORIZATION, "Bearer " + token);
            return request;
        };
    }

    public static RSAKey newKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(UUID.randomUUID().toString()).generate();
        } catch (JOSEException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String startJwksServer() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            byte[] body = new JWKSet(KEY.toPublicJWK()).toString().getBytes(StandardCharsets.UTF_8);
            server.createContext("/auth/jwks", exchange -> {
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream output = exchange.getResponseBody()) {
                    output.write(body);
                }
            });
            server.start();
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/auth/jwks";
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    public record Account(String sub, String fullName, String role, String scope) {
    }
}
