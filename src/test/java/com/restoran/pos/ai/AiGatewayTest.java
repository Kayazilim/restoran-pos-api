package com.restoran.pos.ai;

import com.restoran.pos.security.CurrentUser;
import com.fasterxml.jackson.annotation.JsonPropertyOrder;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.core.retry.RetryPolicy;
import org.springframework.core.retry.RetryTemplate;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Gerçek OllamaChatModel, sahte bir yerel HTTP sunucusuna karşı.
 */
class AiGatewayTest {

    private static final CurrentUser USER = new CurrentUser(
            "00000000-0000-4000-8000-000000000002", "garson1", "Ahmet Garson", Set.of(), Set.of(), null);

    private final List<String> requests = new CopyOnWriteArrayList<>();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String content = "{\\\"ok\\\":true}";
    private volatile long delayMillis;

    record Result(Boolean ok) {
    }

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/api/chat", exchange -> {
            requests.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delayMillis);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            byte[] body = (status == 200
                    ? "{\"model\":\"qwen3:1.7b\",\"created_at\":\"2026-01-01T00:00:00Z\",\"message\":"
                    + "{\"role\":\"assistant\",\"content\":\"" + content + "\"},\"done\":true}"
                    : "{\"error\":\"model not found\"}").getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsSchemaAndLimitsAndSeparatesMessages() {
        Result result = gateway(url(), 10).acquire(USER)
                .generate("Sistem {süslü}", "<v>{veri}</v>", Map.of("veri", "a {b} c"), Result.class);

        assertThat(result.ok()).isTrue();
        assertThat(requests).singleElement().asString()
                .contains("\"model\":\"qwen3:1.7b\"", "\"think\":false", "\"format\":{", "\"num_predict\":64",
                        "\"num_ctx\":2048", "\"temperature\":0.0", "\"role\":\"system\"", "Sistem {süslü}",
                        "<v>a {b} c</v>");
    }

    /** Küçük modelde sonuç, şemadaki alan sırasına bağlıdır (RagMenuAssistant: önce karar, sonra yanıt). */
    @Test
    void schemaKeepsDeclaredFieldOrder() {
        content = "{\\\"zeta\\\":true,\\\"alfa\\\":\\\"x\\\"}";
        gateway(url(), 10).acquire(USER).generate("S", "{veri}", Map.of("veri", "a"), Ordered.class);

        String schema = requests.getLast().substring(requests.getLast().indexOf("\"properties\""));
        assertThat(schema.indexOf("\"zeta\"")).isLessThan(schema.indexOf("\"alfa\""));
    }

    @JsonPropertyOrder({"zeta", "alfa"})
    record Ordered(Boolean zeta, String alfa) {
    }

    @Test
    void invalidOutputIs502() {
        content = "merhaba";
        assertStatus(gateway(url(), 10), 502);
    }

    @Test
    void missingModelAndServerErrorAre503WithoutRetry() {
        status = 404;
        assertStatus(gateway(url(), 10), 503);
        status = 500;
        assertStatus(gateway(url(), 10), 503);
        assertThat(requests).hasSize(2);
    }

    @Test
    void unreachableServerIs503() {
        assertStatus(gateway("http://127.0.0.1:1", 10), 503);
    }

    @Test
    void readTimeoutIs504AndDoesNotRetry() {
        delayMillis = 3000;
        long start = System.nanoTime();
        assertStatus(gateway(url(), 10, Duration.ofSeconds(1)), 504);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(2500));
        assertThat(requests).hasSize(1);
    }

    @Test
    void quotaIsSharedAndRejectsBeforeModelCall() {
        AiGateway gateway = gateway(url(), 1);
        gateway.acquire(USER);
        assertThatThrownBy(() -> gateway.acquire(USER)).isInstanceOfSatisfying(AiQuotaExceededException.class,
                ex -> assertThat(ex.getRetryAfterSeconds()).isBetween(1L, 60L));
        assertThat(requests).isEmpty();
    }

    @Test
    void idleQuotaEntriesAreRemoved() {
        AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
        Clock clock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        AiQuota quota = new AiQuota(clock, 5);
        quota.consume("a");
        quota.consume("b");
        now.set(now.get().plusSeconds(120));
        quota.consume("c");
        assertThat(quota.trackedUsers()).isEqualTo(1);
    }

    private String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void assertStatus(AiGateway gateway, int expected) {
        assertThatThrownBy(() -> gateway.acquire(USER).generate("s", "{v}", Map.of("v", "x"), Result.class))
                .isInstanceOfSatisfying(AiException.class,
                        ex -> assertThat(ex.getStatus().value()).isEqualTo(expected));
    }

    // Süreler geniştir: yüklü makinede soğuk JVM'in ilk çağrısı 1 saniyeyi aşabiliyor.
    private static AiGateway gateway(String baseUrl, int requestsPerMinute) {
        return gateway(baseUrl, requestsPerMinute, Duration.ofSeconds(30));
    }

    private static AiGateway gateway(String baseUrl, int requestsPerMinute, Duration readTimeout) {
        OllamaChatModel model = OllamaChatModel.builder()
                .ollamaApi(AiConfig.ollamaApi(baseUrl, RestClient.builder(),
                        Duration.ofSeconds(5), readTimeout))
                .options(OllamaChatOptions.builder().model("qwen3:1.7b").build())
                .retryTemplate(new RetryTemplate(RetryPolicy.builder().maxRetries(0).build()))
                .build();
        DefaultListableBeanFactory factory = new DefaultListableBeanFactory();
        factory.registerSingleton("chatModel", model);
        return new AiGateway(factory.getBeanProvider(org.springframework.ai.chat.model.ChatModel.class),
                new AiQuota(Clock.systemUTC(), requestsPerMinute), 1000, 64, 2048);
    }
}
