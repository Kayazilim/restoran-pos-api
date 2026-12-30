package com.restoran.pos;

import com.jayway.jsonpath.JsonPath;
import com.restoran.pos.repository.RestaurantTableRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static com.restoran.pos.TestUsers.ADMIN;
import static com.restoran.pos.TestUsers.KITCHEN;
import static com.restoran.pos.TestUsers.WAITER_1;
import static org.hamcrest.Matchers.containsString;
import static com.restoran.pos.TestJwt.bearer;
import static com.restoran.pos.TestJwt.bearerToken;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Actuator erişim kuralları, OpenAPI/Swagger, masa QR hesabı, Bearer şeması ve
 * elle yazılan isteklerdeki (ör. Postman) yaygın hatalara verilen açıklayıcı mesajlar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class SecurityAndPlatformTest {

    private final MockMvc mockMvc;
    private final RestaurantTableRepository tableRepository;

    @Autowired
    SecurityAndPlatformTest(MockMvc mockMvc, RestaurantTableRepository tableRepository) {
        this.mockMvc = mockMvc;
        this.tableRepository = tableRepository;
    }

    @Test
    void healthAndInfoArePublicButManagementEndpointsAreProtected() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.app.name").value("Restoran POS API"))
                .andExpect(jsonPath("$.app.version").value("1.0.0"))
                .andExpect(jsonPath("$.app.description", containsString("Sipariş")));

        mockMvc.perform(get("/actuator/metrics")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/metrics").with(bearer(WAITER_1))).andExpect(status().isForbidden());
        mockMvc.perform(get("/actuator/metrics").with(bearer(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void openApiDocumentAndSwaggerUiAreAvailable() throws Exception {
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].patch").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].put").exists())
                .andExpect(jsonPath("$.paths['/api/products/{id}'].delete").exists())
                .andExpect(jsonPath("$.components.schemas.ApiError").exists())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
        mockMvc.perform(get("/swagger-ui/index.html"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Swagger UI")));
    }

    @Test
    void newTableGetsItsOwnQrCustomerAccount() throws Exception {
        String response = mockMvc.perform(post("/api/tables").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableNumber\": 2001, \"capacity\": 2, \"location\": \"Teras\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.table.tableNumber").value(2001))
                .andExpect(jsonPath("$.qrCredentials.username").value("masa-2001"))
                .andReturn().getResponse().getContentAsString();
        long tableId = ((Number) JsonPath.read(response, "$.table.id")).longValue();
        String customerSub = tableRepository.findById(tableId).orElseThrow().getCustomerSub();

        // Hesabıyla token alan müşteri yalnızca kendi masasını görür
        mockMvc.perform(get("/api/tables").with(bearerToken(TestJwt.sign(TestJwt.claims("masa-2001", TestJwt.customer(
                        customerSub, 2001)).build(),
                        TestJwt.KEY, "at+jwt"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tableNumber").value(2001));
    }

    @Test
    void commonManualRequestMistakesGetClearTurkishMessages() throws Exception {
        // Postman'de elle yazılan isteklerde sık görülen hatalar; her biri ortak hata modeli ve Türkçe açıklamayla döner.
        mockMvc.perform(get("/api/products/").with(bearer(ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(
                        "İstenen adres bulunamadı: /api/products/ (adresin sonundaki '/' işaretini kaldırıp tekrar deneyin)"));

        mockMvc.perform(post("/api/products").with(bearer(ADMIN))
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("{\"name\": \"X\"}"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message", containsString("application/json")));

        mockMvc.perform(post("/api/products").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"X\", \"category\": \"Y\", \"price\": \"abc\", \"stockQuantity\": 1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("'price' alanı için geçersiz değer: 'abc'. Sayısal bir değer bekleniyor."));

        mockMvc.perform(patch("/api/kitchen/orders/1").with(bearer(KITCHEN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\": \"HAZIR\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("'status' alanı için geçersiz değer: 'HAZIR'.")))
                .andExpect(jsonPath("$.message", containsString("PREPARING")))
                .andExpect(jsonPath("$.details").doesNotExist());

        mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": 1, \"items\": [{\"productId\": 10, \"quantity\": 1}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("'Idempotency-Key' başlığı zorunludur."));
    }
}
