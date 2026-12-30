package com.restoran.pos;

import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.identity.IdentityUnavailableException;
import com.restoran.pos.identity.IdentityUser;
import com.restoran.pos.identity.RestIdentityClient;
import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.security.CurrentUserAuthentication;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Gerçek HTTP istemcisi: token iletimi ve hata çevirisi. */
class RestIdentityClientTest {

    private final CurrentUserAuthentication admin = new CurrentUserAuthentication(
            new CurrentUser(TestJwt.sub(1), "yonetici", "Ayşe", Set.of("YONETICI"), Set.of(), null),
            Jwt.withTokenValue("yonetici-tokeni").header("alg", "RS256").claim("sub", "x").build());

    @Test
    void forwardsBearerTokenAndTranslatesErrors() throws Exception {
        AtomicReference<String> authorization = new AtomicReference<>();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            boolean create = exchange.getRequestMethod().equals("POST");
            byte[] body = ("{\"sub\":\"s\",\"username\":\"garson1\",\"fullName\":\"Ahmet\",\"enabled\":true,"
                    + "\"roles\":[\"GARSON\"]}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(create ? 409 : 200, body.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        try {
            RestIdentityClient client = new RestIdentityClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(), 1000, 1000);
            IdentityUser user = TestAuth.runAs(admin, () -> client.findUser("s"));
            assertThat(user.roles()).containsExactly("GARSON");
            assertThat(authorization.get()).isEqualTo("Bearer yonetici-tokeni");
            assertThatThrownBy(() -> TestAuth.runAs(admin, () -> client.createTableAccount(1)))
                    .isInstanceOf(ConflictException.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void unreachableServiceIsReportedAsUnavailable() {
        RestIdentityClient client = new RestIdentityClient("http://127.0.0.1:1", 500, 500);
        assertThatThrownBy(() -> TestAuth.runAs(admin, () -> client.findUser("s")))
                .isInstanceOf(IdentityUnavailableException.class);
    }
}
