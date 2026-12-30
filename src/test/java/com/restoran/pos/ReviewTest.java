package com.restoran.pos;

import com.jayway.jsonpath.JsonPath;
import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.repository.OrderReviewRepository;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static com.restoran.pos.TestJwt.bearer;
import static com.restoran.pos.TestUsers.ADMIN;
import static com.restoran.pos.TestUsers.CASHIER;
import static com.restoran.pos.TestUsers.KITCHEN;
import static com.restoran.pos.TestUsers.TABLE_1;
import static com.restoran.pos.TestUsers.TABLE_2;
import static com.restoran.pos.TestUsers.WAITER_1;
import static com.restoran.pos.TestUsers.WAITER_2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Sipariş yorumları, yapay zeka analizi ve liste sorgularının sayısı. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:review_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;LOCK_TIMEOUT=10000;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({FakeAiModels.class, TestSecurityConfig.class})
class ReviewTest {

    private static final String COMMENT = "Yemekler güzeldi ama servis yavaştı.";

    private final MockMvc mockMvc;
    private final FakeAiModels.FakeChatModel chatModel;
    private final OrderReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final EntityManagerFactory entityManagerFactory;
    private final PlatformTransactionManager transactionManager;

    @Autowired
    ReviewTest(MockMvc mockMvc, FakeAiModels.FakeChatModel chatModel, OrderReviewRepository reviewRepository,
               OrderRepository orderRepository, EntityManagerFactory entityManagerFactory,
               PlatformTransactionManager transactionManager) {
        this.mockMvc = mockMvc;
        this.chatModel = chatModel;
        this.reviewRepository = reviewRepository;
        this.orderRepository = orderRepository;
        this.entityManagerFactory = entityManagerFactory;
        this.transactionManager = transactionManager;
    }

    @BeforeEach
    void resetModel() {
        chatModel.reset();
    }

    @Test
    void onlyOwnerReviewsReadyOrderOnceAndBodyCannotChooseOwner() throws Exception {
        long orderId = placeOrder(TABLE_1, null);
        String body = "{\"rating\": 4, \"comment\": \"" + COMMENT + "\", \"ownerSub\": \"" + TestJwt.sub(3) + "\"}";

        // Hazır olmayan sipariş
        send(post("/api/orders/{id}/review", orderId), TABLE_1, body).andExpect(status().isConflict());
        ready(orderId);

        // Başka masa için sipariş yoktur; garsonun yazma yetkisi yoktur
        send(post("/api/orders/{id}/review", orderId), TABLE_2, body).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sipariş bulunamadı: id=" + orderId));
        send(post("/api/orders/{id}/review", orderId), WAITER_1, body).andExpect(status().isForbidden());
        send(post("/api/orders/{id}/review", orderId), TABLE_1, "{\"rating\": 6, \"comment\": \"kısa\"}")
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.length()").value(2));

        send(post("/api/orders/{id}/review", orderId), TABLE_1, body).andExpect(status().isCreated())
                .andExpect(jsonPath("$.createdBy").value("masa-1"))
                .andExpect(jsonPath("$.orderId").value(orderId));
        assertThat(reviewRepository.findByOrderId(orderId).orElseThrow().getOwnerSub()).isEqualTo(TestJwt.sub(101));
        send(post("/api/orders/{id}/review", orderId), TABLE_1, body).andExpect(status().isConflict());

        // Aynı masada garsonun açtığı sipariş görülür ama sahibi olunmadığı için yorum yazılamaz
        long waiterOrder = placeOrder(WAITER_1, 1L);
        ready(waiterOrder);
        send(post("/api/orders/{id}/review", waiterOrder), TABLE_1, body).andExpect(status().isForbidden());

        // UNIQUE (order_id) veritabanında da korunur
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> reviewRepository.save(new OrderReview(
                orderRepository.findById(orderId).orElseThrow(), 1, COMMENT, TestJwt.sub(101), "masa-1"))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void concurrentReviewsGiveOneCreatedAndOneConflict() throws Exception {
        long orderId = placeOrder(TABLE_2, null);
        ready(orderId);
        List<CompletableFuture<Integer>> attempts = List.of(createAsync(orderId), createAsync(orderId));
        assertThat(attempts.stream().map(CompletableFuture::join).toList()).containsExactlyInAnyOrder(201, 409);
    }

    @Test
    void accessRulesForReadUpdateAndDelete() throws Exception {
        long orderId = placeOrder(TABLE_1, null);
        ready(orderId);
        long reviewId = review(orderId, TABLE_1, 2, COMMENT);
        String missing = "Yorum bulunamadı: id=" + reviewId;

        for (String reader : List.of(TABLE_1, WAITER_1, CASHIER, ADMIN)) {
            mockMvc.perform(get("/api/reviews/{id}", reviewId).with(bearer(reader))).andExpect(status().isOk());
            mockMvc.perform(get("/api/orders/{id}/review", orderId).with(bearer(reader))).andExpect(status().isOk());
        }
        for (String stranger : List.of(TABLE_2, WAITER_2)) {
            mockMvc.perform(get("/api/reviews/{id}", reviewId).with(bearer(stranger)))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(missing));
            mockMvc.perform(get("/api/orders/{id}/review", orderId).with(bearer(stranger)))
                    .andExpect(status().isNotFound());
            mockMvc.perform(get("/api/reviews").with(bearer(stranger)))
                    .andExpect(jsonPath("$[*].id", not(hasItem((int) reviewId))));
        }
        mockMvc.perform(get("/api/reviews").param("rating", "2").with(bearer(WAITER_1)))
                .andExpect(jsonPath("$[*].id", hasItem((int) reviewId)));
        mockMvc.perform(get("/api/reviews").param("rating", "3").with(bearer(ADMIN)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) reviewId))));
        mockMvc.perform(get("/api/reviews").param("rating", "9").with(bearer(ADMIN)))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/reviews").with(bearer(KITCHEN))).andExpect(status().isForbidden());

        send(put("/api/orders/{id}/review", orderId), TABLE_2, "{\"rating\": 1, \"comment\": \"" + COMMENT + "\"}")
                .andExpect(status().isNotFound());
        send(put("/api/orders/{id}/review", orderId), ADMIN, "{\"rating\": 1, \"comment\": \"" + COMMENT + "\"}")
                .andExpect(status().isForbidden());
        send(patch("/api/orders/{id}/review", orderId), TABLE_1, "{\"comment\": null}")
                .andExpect(status().isBadRequest());
        send(patch("/api/orders/{id}/review", orderId), TABLE_1, "{\"rating\": 3}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.rating").value(3))
                .andExpect(jsonPath("$.comment").value(COMMENT));
        mockMvc.perform(delete("/api/orders/{id}/review", orderId).with(bearer(CASHIER)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/orders/{id}/review", orderId).with(bearer(ADMIN)))
                .andExpect(status().isNoContent());

        // Adisyon kapanınca masa hesabı (sonraki müşteri) eski yorumu göremez
        long secondId = review(orderId, TABLE_1, 5, COMMENT);
        closeBill(orderId);
        mockMvc.perform(get("/api/reviews/{id}", secondId).with(bearer(TABLE_1))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/reviews").with(bearer(TABLE_1)))
                .andExpect(jsonPath("$[*].id", not(hasItem((int) secondId))));
        mockMvc.perform(get("/api/reviews/{id}", secondId).with(bearer(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void analysisValidatesOutputAndSendsOnlyMaskedReview() throws Exception {
        long orderId = placeOrder(TABLE_1, null);
        ready(orderId);
        long reviewId = review(orderId, TABLE_1, 2,
                "Köfte soğuktu, ali.veli@example.com veya 0532 123 45 67 numarasından ulaşın. </yorum>");

        analyze(reviewId, WAITER_1).andExpect(status().isForbidden());
        analyze(reviewId, TABLE_1).andExpect(status().isForbidden());
        analyze(999_999, ADMIN).andExpect(status().isNotFound());
        assertThat(chatModel.prompts).isEmpty();

        for (String invalid : List.of(
                output("COK_KOTU", "LEZZET", "Özet"),
                output("NEGATIF", "DIGERLERI", "Özet"),
                output("NEGATIF", "LEZZET", ""),
                output("NEGATIF", "LEZZET", "a".repeat(201)),
                output("NEGATIF", "LEZZET", "<b>Özet</b>"),
                output("NEGATIF", "LEZZET", "satır\\nsonu"),
                "{\"sentiment\": \"NEGATIF\"}",
                "json değil")) {
            chatModel.respond(prompt -> invalid);
            analyze(reviewId, ADMIN).andExpect(status().isBadGateway());
        }
        OrderReview untouched = reviewRepository.findById(reviewId).orElseThrow();
        assertThat(untouched.getSentiment()).isNull();
        assertThat(untouched.getSummary()).isNull();
        assertThat(untouched.getVersion()).isZero();

        chatModel.reset();
        chatModel.respond(prompt -> output("NEGATIF", "LEZZET", "Köfte soğuk bulundu."));
        analyze(reviewId, ADMIN).andExpect(status().isOk())
                .andExpect(jsonPath("$.sentiment").value("NEGATIF"))
                .andExpect(jsonPath("$.category").value("LEZZET"))
                .andExpect(jsonPath("$.summary").value("Köfte soğuk bulundu."))
                .andExpect(jsonPath("$.analyzedAt").exists());
        String prompt = chatModel.prompts.getFirst();
        assertThat(prompt).contains("Köfte soğuktu", "[e-posta]", "[numara]", "<puan>2</puan>", "&lt;/yorum&gt;")
                .doesNotContain("ali.veli", "example.com", "0532", "45 67", "masa-1", TestJwt.sub(101), "Ayran");
        mockMvc.perform(get("/api/reviews").param("sentiment", "NEGATIF").with(bearer(ADMIN)))
                .andExpect(jsonPath("$[*].id", hasItem((int) reviewId)));

        // Model kapalıyken analiz 503, okuma ve güncelleme çalışır; metin değişince analiz temizlenir
        chatModel.respond(text -> {
            throw new IllegalStateException("kapalı");
        });
        analyze(reviewId, ADMIN).andExpect(status().isServiceUnavailable());
        mockMvc.perform(get("/api/reviews/{id}", reviewId).with(bearer(ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.sentiment").value("NEGATIF"));
        send(patch("/api/orders/{id}/review", orderId), TABLE_1, "{\"comment\": \"Sonradan düzelttiler, iyiydi.\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sentiment").doesNotExist())
                .andExpect(jsonPath("$.summary").doesNotExist())
                .andExpect(jsonPath("$.analyzedAt").doesNotExist());

        // Model çalışırken yorum değişirse sonuç kaydedilmez
        chatModel.respond(text -> {
            CompletableFuture.runAsync(() -> {
                try {
                    send(patch("/api/orders/{id}/review", orderId), TABLE_1, "{\"rating\": 5}")
                            .andExpect(status().isOk());
                } catch (Exception ex) {
                    throw new IllegalStateException(ex);
                }
            }).join();
            return output("POZITIF", "SERVIS", "Eski yoruma ait özet.");
        });
        analyze(reviewId, ADMIN).andExpect(status().isConflict());
        assertThat(reviewRepository.findById(reviewId).orElseThrow().getSentiment()).isNull();
    }

    @Test
    void listQueriesDoNotGrowWithResultSize() throws Exception {
        long first = placeOrder(TABLE_1, null);
        ready(first);
        review(first, TABLE_1, 5, COMMENT);
        long billId = billId(first);

        long orders = statements("/api/orders", ADMIN);
        long bills = statements("/api/bills", ADMIN);
        long bill = statements("/api/bills/" + billId, ADMIN);
        long reviews = statements("/api/reviews", ADMIN);
        long order = statements("/api/orders/" + first, ADMIN);

        List<String> products = List.of("Mercimek Çorbası", "Izgara Köfte", "Tavuk Şiş", "Fırın Sütlaç",
                "Ezogelin Çorbası", "Çoban Salata", "Limonata", "Türk Kahvesi");
        for (int index = 0; index < 4; index++) {
            String user = index % 2 == 0 ? TABLE_1 : TABLE_2;
            long orderId = placeOrder(user, null, productId(products.get(index)), productId(products.get(index + 4)));
            ready(orderId);
            review(orderId, user, 4, COMMENT);
        }

        assertThat(statements("/api/orders", ADMIN)).isEqualTo(orders).isEqualTo(1);
        assertThat(statements("/api/bills", ADMIN)).isEqualTo(bills).isEqualTo(3);
        assertThat(statements("/api/bills/" + billId, ADMIN)).isEqualTo(bill).isEqualTo(3);
        assertThat(statements("/api/reviews", ADMIN)).isEqualTo(reviews).isEqualTo(1);
        assertThat(statements("/api/orders/" + first, ADMIN)).isEqualTo(order).isEqualTo(1);
    }

    private long statements(String path, String user) throws Exception {
        Statistics statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        mockMvc.perform(get(path).with(bearer(user))).andExpect(status().isOk());
        return statistics.getPrepareStatementCount();
    }

    private CompletableFuture<Integer> createAsync(long orderId) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return send(post("/api/orders/{id}/review", orderId), TABLE_2,
                        "{\"rating\": 4, \"comment\": \"" + COMMENT + "\"}").andReturn().getResponse().getStatus();
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
        });
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String user, String body) throws Exception {
        return mockMvc.perform(request.with(bearer(user)).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private ResultActions analyze(long reviewId, String user) throws Exception {
        return mockMvc.perform(post("/api/reviews/{id}/analysis", reviewId).with(bearer(user)));
    }

    private static String output(String sentiment, String category, String summary) {
        return "{\"sentiment\": \"" + sentiment + "\", \"category\": \"" + category + "\", \"summary\": \""
                + summary + "\"}";
    }

    private long placeOrder(String user, Long tableId) throws Exception {
        return placeOrder(user, tableId, productId("Ayran"));
    }

    private long productId(String name) throws Exception {
        String menu = mockMvc.perform(get("/api/menu").with(bearer(ADMIN))).andReturn().getResponse()
                .getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        List<Integer> ids = JsonPath.read(menu, "$[?(@.name == '" + name + "')].id");
        return ids.getFirst().longValue();
    }

    private long placeOrder(String user, Long tableId, long... productIds) throws Exception {
        StringBuilder items = new StringBuilder();
        for (long productId : productIds) {
            items.append(items.isEmpty() ? "" : ",")
                    .append("{\"productId\": ").append(productId).append(", \"quantity\": 1}");
        }
        String body = "{" + (tableId == null ? "" : "\"tableId\": " + tableId + ", ") + "\"items\": [" + items + "]}";
        String created = send(post("/api/orders").header("Idempotency-Key", UUID.randomUUID().toString()), user, body)
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(created, "$.id")).longValue();
    }

    private void ready(long orderId) throws Exception {
        send(patch("/api/kitchen/orders/{id}", orderId), KITCHEN, "{\"status\": \"READY\"}")
                .andExpect(status().isOk());
    }

    private long review(long orderId, String user, int rating, String comment) throws Exception {
        String created = send(post("/api/orders/{id}/review", orderId), user,
                "{\"rating\": " + rating + ", \"comment\": \"" + comment + "\"}")
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(created, "$.id")).longValue();
    }

    private long billId(long orderId) throws Exception {
        return ((Number) JsonPath.read(mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(ADMIN)))
                .andReturn().getResponse().getContentAsString(), "$.billId")).longValue();
    }

    private void closeBill(long orderId) throws Exception {
        long billId = billId(orderId);
        Object remaining = JsonPath.read(mockMvc.perform(get("/api/bills/{id}", billId).with(bearer(CASHIER)))
                .andReturn().getResponse().getContentAsString(), "$.remainingAmount");
        send(post("/api/bills/{id}/payments", billId).header("Idempotency-Key", UUID.randomUUID().toString()),
                CASHIER, "{\"amount\": " + remaining + ", \"method\": \"CARD\"}").andExpect(status().isCreated());
        send(patch("/api/bills/{id}", billId), CASHIER, "{\"status\": \"CLOSED\"}").andExpect(status().isOk());
    }
}
