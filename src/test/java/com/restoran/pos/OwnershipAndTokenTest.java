package com.restoran.pos;

import com.jayway.jsonpath.JsonPath;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.PlainJWT;
import com.nimbusds.jwt.SignedJWT;
import com.restoran.pos.dto.table.TableCreateRequest;
import com.restoran.pos.dto.table.TablePatchRequest;
import com.restoran.pos.notification.KitchenNotifier;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.repository.ProductRepository;
import com.restoran.pos.repository.RestaurantTableRepository;
import com.restoran.pos.service.TableService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static com.restoran.pos.TestJwt.bearer;
import static com.restoran.pos.TestJwt.bearerToken;
import static com.restoran.pos.TestUsers.ADMIN;
import static com.restoran.pos.TestUsers.CASHIER;
import static com.restoran.pos.TestUsers.TABLE_1;
import static com.restoran.pos.TestUsers.TABLE_2;
import static com.restoran.pos.TestUsers.WAITER_1;
import static com.restoran.pos.TestUsers.WAITER_2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Kayıt sahipliği, token doğrulama, CORS ve kimlik servisiyle tutarlılık. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class OwnershipAndTokenTest {

    private final MockMvc mockMvc;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final RestaurantTableRepository tableRepository;
    private final TableService tableService;
    private final KitchenNotifier kitchenNotifier;
    private final FakeIdentityClient identity;
    private final TestAuth testAuth;
    private final PlatformTransactionManager transactionManager;

    @Autowired
    OwnershipAndTokenTest(MockMvc mockMvc, OrderRepository orderRepository, ProductRepository productRepository,
                          RestaurantTableRepository tableRepository, TableService tableService,
                          KitchenNotifier kitchenNotifier, FakeIdentityClient identity, TestAuth testAuth,
                          PlatformTransactionManager transactionManager) {
        this.mockMvc = mockMvc;
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.tableRepository = tableRepository;
        this.tableService = tableService;
        this.kitchenNotifier = kitchenNotifier;
        this.identity = identity;
        this.testAuth = testAuth;
        this.transactionManager = transactionManager;
    }

    @Test
    void anotherWaitersRecordsLookLikeMissingAndStayUnchanged() throws Exception {
        String created = placeOrder(WAITER_1, "{\"tableId\": 2, \"note\": \"ilk\", " + items() + "}",
                UUID.randomUUID().toString());
        long orderId = id(created, "$.id");
        long billId = id(created, "$.billId");
        String missing = "Sipariş bulunamadı: id=" + orderId;

        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(WAITER_2)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(missing));
        mockMvc.perform(put("/api/orders/{id}", orderId).with(bearer(WAITER_2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\": \"x\", " + items() + "}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(missing));
        mockMvc.perform(patch("/api/orders/{id}", orderId).with(bearer(WAITER_2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\": \"x\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/orders/{id}", orderId).with(bearer(WAITER_2)))
                .andExpect(status().isNotFound());
        assertThat(orderRepository.findById(orderId)).get()
                .extracting(order -> order.getNote()).isEqualTo("ilk");

        // Liste ayrımı
        mockMvc.perform(get("/api/orders").with(bearer(WAITER_2)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id", not(hasItem((int) orderId))));
        mockMvc.perform(get("/api/orders").with(bearer(WAITER_1)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id", hasItem((int) orderId)));
        mockMvc.perform(get("/api/orders").param("tableId", "2").with(bearer(WAITER_2)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value("Masa bulunamadı: id=2"));
        mockMvc.perform(get("/api/orders").param("tableId", "2").with(bearer(TABLE_1)))
                .andExpect(status().isNotFound());

        // Masa ve adisyon
        mockMvc.perform(get("/api/tables/2").with(bearer(WAITER_2))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bills/{id}", billId).with(bearer(WAITER_2))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bills/{id}/payments", billId).with(bearer(WAITER_2))).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/bills").with(bearer(WAITER_2)))
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].id", not(hasItem((int) billId))));

        // Müşteri kendi masasının siparişini değiştiremez (403); başka masanın müşterisi için kayıt yoktur (404)
        mockMvc.perform(patch("/api/orders/{id}", orderId).with(bearer(TABLE_2))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\": \"x\"}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/orders/{id}", orderId).with(bearer(TABLE_1))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\": \"x\"}"))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.message").value(missing));

        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(ADMIN))).andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(CASHIER))).andExpect(status().isOk());
    }

    @Test
    void ownerComesFromTokenAndReplayOfAClosedBillLeaksNothing() throws Exception {
        String key = UUID.randomUUID().toString();
        String body = "{\"ownerSub\": \"" + TestJwt.sub(3) + "\", " + items() + "}";
        String created = placeOrder(TABLE_1, body, key);
        long orderId = id(created, "$.id");
        long billId = id(created, "$.billId");
        assertThat(orderRepository.findById(orderId).orElseThrow().getOwnerSub()).isEqualTo(TestJwt.sub(101));

        mockMvc.perform(patch("/api/orders/{id}", orderId).with(bearer(WAITER_1))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"note\": \"n\", \"ownerSub\": \"" + TestJwt.sub(3) + "\"}"));
        assertThat(orderRepository.findById(orderId).orElseThrow().getOwnerSub()).isEqualTo(TestJwt.sub(101));

        String total = String.valueOf((Object) JsonPath.read(mockMvc.perform(get("/api/bills/{id}", billId)
                .with(bearer(CASHIER))).andReturn().getResponse().getContentAsString(), "$.remainingAmount"));
        mockMvc.perform(post("/api/bills/{id}/payments", billId).with(bearer(CASHIER))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\": " + total + ", \"method\": \"CARD\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(patch("/api/bills/{id}", billId).with(bearer(CASHIER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"CLOSED\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/orders").with(bearer(TABLE_1)).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.id").doesNotExist())
                .andExpect(jsonPath("$.items").doesNotExist());
    }

    @Test
    void invalidTokensAreRejectedWith401() throws Exception {
        Instant past = Instant.now().minusSeconds(3600);
        List<String> tokens = List.of(
                TestJwt.token(ADMIN, claims -> claims.expirationTime(Date.from(past))),
                TestJwt.token(ADMIN, claims -> claims.expirationTime(null)),
                TestJwt.token(ADMIN, claims -> claims.notBeforeTime(Date.from(Instant.now().plusSeconds(3600)))),
                TestJwt.token(ADMIN, claims -> claims.audience("baska-api")),
                TestJwt.token(ADMIN, claims -> claims.issuer("http://baska")),
                TestJwt.token(ADMIN, claims -> claims.claim("scope", null)),
                TestJwt.token(ADMIN, claims -> claims.claim("roles", "YONETICI")),
                TestJwt.token(ADMIN, claims -> claims.claim("preferred_username", null)),
                TestJwt.sign(TestJwt.claims(ADMIN).build(), TestJwt.KEY, "JWT"),
                TestJwt.sign(TestJwt.claims(ADMIN).build(), TestJwt.KEY, null),
                TestJwt.sign(TestJwt.claims(ADMIN).build(), TestJwt.newKey(), "at+jwt"),
                hs256(),
                new PlainJWT(TestJwt.claims(ADMIN).build()).serialize(),
                // Masası olmayan müşteri hesabı
                TestJwt.sign(TestJwt.claims("masa-9", TestJwt.customer(UUID.randomUUID().toString(), 9)).build(),
                        TestJwt.KEY, "at+jwt"),
                "bozuk");
        for (String token : tokens) {
            mockMvc.perform(get("/api/menu").with(bearerToken(token)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"));
        }
        mockMvc.perform(get("/api/menu").with(bearer(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void corsPreflightNeedsNoTokenAndUnknownOriginIsRejected() throws Exception {
        mockMvc.perform(options("/api/orders").header(HttpHeaders.ORIGIN, "http://localhost:3000")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,Idempotency-Key"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:3000"));
        mockMvc.perform(options("/api/orders").header(HttpHeaders.ORIGIN, "http://kotu.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    void requestIdIsEchoedOrReplaced() throws Exception {
        mockMvc.perform(get("/actuator/health").header("X-Request-Id", "istek-12345678"))
                .andExpect(header().string("X-Request-Id", "istek-12345678"));
        mockMvc.perform(get("/actuator/health").header("X-Request-Id", "kötü değer"))
                .andExpect(header().string("X-Request-Id", not("kötü değer")));
    }

    @Test
    void tableChangesAreNotAppliedWhileIdentityServiceIsDown() throws Exception {
        long tableId = id(mockMvc.perform(post("/api/tables").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"tableNumber\": 4001, \"capacity\": 2}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.table.id");
        identity.setDown(true);
        try {
            mockMvc.perform(post("/api/tables").with(bearer(ADMIN))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"tableNumber\": 4002, \"capacity\": 2}"))
                    .andExpect(status().isServiceUnavailable());
            mockMvc.perform(patch("/api/tables/{id}", tableId).with(bearer(ADMIN))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"tableNumber\": 4003}"))
                    .andExpect(status().isServiceUnavailable());
            mockMvc.perform(delete("/api/tables/{id}", tableId).with(bearer(ADMIN)))
                    .andExpect(status().isServiceUnavailable());
        } finally {
            identity.setDown(false);
        }
        assertThat(tableRepository.existsByTableNumber(4002, null)).isFalse();
        assertThat(tableRepository.findById(tableId)).get()
                .extracting(table -> table.getTableNumber()).isEqualTo(4001);
        mockMvc.perform(delete("/api/tables/{id}", tableId).with(bearer(ADMIN))).andExpect(status().isNoContent());
        assertThat(identity.hasAccountNamed("masa-4001")).isFalse();
    }

    @Test
    void rolledBackTableChangesAreCompensatedInIdentityService() {
        var admin = testAuth.authentication(ADMIN);
        long tableId = TestAuth.runAs(admin, () -> tableService.create(
                new TableCreateRequest(4100, 2, null, null, true))).table().id();
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);

        TestAuth.runAs(admin, () -> transaction.execute(state -> {
            tableService.create(new TableCreateRequest(4101, 2, null, null, true));
            tableService.patch(tableId, new TablePatchRequest(null, 4102, null, null, null, null));
            state.setRollbackOnly();
            return null;
        }));

        assertThat(identity.hasAccountNamed("masa-4101")).isFalse();
        assertThat(identity.hasAccountNamed("masa-4102")).isFalse();
        assertThat(identity.hasAccountNamed("masa-4100")).isTrue();
    }

    @Test
    void explicitNullWaiterInTablePatchIsRejectedAndAssignmentStays() throws Exception {
        mockMvc.perform(patch("/api/tables/5").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"waiterSub\": null}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("waiterSub"))
                .andExpect(jsonPath("$.requestId").isNotEmpty());
        mockMvc.perform(get("/api/tables/5").with(bearer(ADMIN)))
                .andExpect(jsonPath("$.waiterSub").value(TestJwt.sub(3)));
    }

    @Test
    void onlyActiveWaitersCanBeAssigned() throws Exception {
        for (String sub : List.of(TestJwt.sub(4), TestJwt.sub(6))) {
            mockMvc.perform(patch("/api/tables/6").with(bearer(ADMIN))
                            .contentType(MediaType.APPLICATION_JSON).content("{\"waiterSub\": \"" + sub + "\"}"))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void eventStreamCannotOutliveTheToken() {
        var emitter = kitchenNotifier.subscribe("mutfak", Instant.now().plusSeconds(60));
        assertThat(emitter.getTimeout()).isPositive().isLessThanOrEqualTo(60_000L);
        emitter.complete();
    }

    private static String hs256() throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.HS256)
                .type(new JOSEObjectType("at+jwt")).keyID(TestJwt.KEY.getKeyID()).build(), TestJwt.claims(ADMIN).build());
        jwt.sign(new MACSigner(TestJwt.KEY.toRSAPublicKey().getEncoded()));
        return jwt.serialize();
    }

    private String items() {
        Long productId = productRepository.findAll().stream()
                .filter(product -> product.getName().equals("Çoban Salata"))
                .findFirst().orElseThrow().getId();
        return "\"items\": [{\"productId\": " + productId + ", \"quantity\": 1}]";
    }

    private String placeOrder(String username, String body, String key) throws Exception {
        return mockMvc.perform(post("/api/orders").with(bearer(username)).header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
    }

    private static long id(String json, String path) {
        return ((Number) JsonPath.read(json, path)).longValue();
    }
}
