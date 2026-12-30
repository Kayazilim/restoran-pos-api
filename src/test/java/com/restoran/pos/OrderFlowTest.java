package com.restoran.pos;

import com.jayway.jsonpath.JsonPath;
import com.restoran.pos.dto.product.ProductResponse;
import com.restoran.pos.repository.BillRepository;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.service.ProductService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static com.restoran.pos.TestUsers.ADMIN;
import static com.restoran.pos.TestUsers.CASHIER;
import static com.restoran.pos.TestUsers.KITCHEN;
import static com.restoran.pos.TestUsers.TABLE_1;
import static com.restoran.pos.TestUsers.TABLE_2;
import static com.restoran.pos.TestUsers.WAITER_1;
import static com.restoran.pos.TestUsers.WAITER_2;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static com.restoran.pos.TestJwt.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Masa 1 üzerinden uçtan uca akış: QR müşteri siparişi, idempotency, kayıt sahipliği, mutfak, kasa;
 * ayrıca siparişin DELETE ile veritabanından silinmesi.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class OrderFlowTest {

    private final MockMvc mockMvc;
    private final ProductService productService;
    private final OrderRepository orderRepository;
    private final BillRepository billRepository;
    private final TestAuth testAuth;

    @Autowired
    OrderFlowTest(MockMvc mockMvc, ProductService productService, OrderRepository orderRepository,
                  BillRepository billRepository, TestAuth testAuth) {
        this.mockMvc = mockMvc;
        this.productService = productService;
        this.orderRepository = orderRepository;
        this.billRepository = billRepository;
        this.testAuth = testAuth;
    }

    @Test
    void customerOrderKitchenAndCashierFlow() throws Exception {
        ProductResponse ayran = findProduct("Ayran");
        String orderKey = UUID.randomUUID().toString();
        String orderBody = "{\"items\": [{\"productId\": %d, \"quantity\": 2, \"note\": \"Soğuk olsun\"}]}"
                .formatted(ayran.id());

        // 1) QR müşteri kendi masasına sipariş verir → 201
        String created = mockMvc.perform(post("/api/orders").with(bearer(TABLE_1))
                        .header("Idempotency-Key", orderKey)
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.channel").value("QR_MENU"))
                .andExpect(jsonPath("$.tableNumber").value(1))
                .andExpect(jsonPath("$.totalAmount").value(100.00))
                .andReturn().getResponse().getContentAsString();
        long orderId = ((Number) JsonPath.read(created, "$.id")).longValue();
        long billId = ((Number) JsonPath.read(created, "$.billId")).longValue();

        // 2) Aynı Idempotency-Key ile tekrar (çift tıklama) → aynı sipariş, 200, stok tekrar düşmez
        mockMvc.perform(post("/api/orders").with(bearer(TABLE_1))
                        .header("Idempotency-Key", orderKey)
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.id").value(orderId));
        assertThat(findProduct("Ayran").stockQuantity()).isEqualTo(ayran.stockQuantity() - 2);

        // 3) Kayıt sahipliği: başka masanın müşterisi ve başka garson erişemez, masanın garsonu erişir
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(TABLE_1)))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(TABLE_2)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(WAITER_2)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Sipariş bulunamadı: id=" + orderId));
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(WAITER_1)))
                .andExpect(status().isOk());

        // 4) Müşteri verdiği siparişi düzenleyemez; garson düzenler (PATCH yalnızca notu değiştirir)
        mockMvc.perform(put("/api/orders/{id}", orderId).with(bearer(TABLE_1))
                        .contentType(MediaType.APPLICATION_JSON).content(orderBody))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/orders/{id}", orderId).with(bearer(WAITER_1))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"note\": \"Pipetli\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.note").value("Pipetli"))
                .andExpect(jsonPath("$.items[0].quantity").value(2));

        // 5) Mutfak görünümü fiyat içermez; durum Onaylandı → Hazırlanıyor → Hazır
        mockMvc.perform(get("/api/kitchen/orders/{id}", orderId).with(bearer(KITCHEN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tableNumber").value(1))
                .andExpect(jsonPath("$.totalAmount").doesNotExist())
                .andExpect(jsonPath("$.items[0].unitPrice").doesNotExist());
        mockMvc.perform(patch("/api/kitchen/orders/{id}", orderId).with(bearer(KITCHEN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"PREPARING\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PREPARING"));

        // Mutfağın hazırlamaya başladığı sipariş silinemez
        mockMvc.perform(delete("/api/orders/{id}", orderId).with(bearer(WAITER_1)))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/kitchen/orders/{id}", orderId).with(bearer(KITCHEN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"READY\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/kitchen/orders/{id}", orderId).with(bearer(KITCHEN))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"PREPARING\"}"))
                .andExpect(status().isConflict());

        // 6) Müşteri hesabını görür; kasiyer açık adisyonları görür, ödeme alır (idempotent) ve kapatır
        mockMvc.perform(get("/api/bills/{id}", billId).with(bearer(TABLE_1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.remainingAmount").value(100.00));
        mockMvc.perform(get("/api/bills").param("status", "OPEN").with(bearer(CASHIER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem((int) billId)));

        String paymentKey = UUID.randomUUID().toString();
        String paymentBody = "{\"amount\": 100.00, \"method\": \"CARD\"}";
        mockMvc.perform(post("/api/bills/{id}/payments", billId).with(bearer(CASHIER))
                        .header("Idempotency-Key", paymentKey)
                        .contentType(MediaType.APPLICATION_JSON).content(paymentBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.remainingAmount").value(0));
        mockMvc.perform(post("/api/bills/{id}/payments", billId).with(bearer(CASHIER))
                        .header("Idempotency-Key", paymentKey)
                        .contentType(MediaType.APPLICATION_JSON).content(paymentBody))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"))
                .andExpect(jsonPath("$.paidAmount").value(100.00));

        mockMvc.perform(patch("/api/bills/{id}", billId).with(bearer(CASHIER))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\": \"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // 7) Kapanan adisyon, masaya yeni oturuşta gelen müşteriye gösterilmez
        mockMvc.perform(get("/api/bills/{id}", billId).with(bearer(TABLE_1)))
                .andExpect(status().isNotFound());
    }

    @Test
    void insufficientStockReturns409AndNothingIsSaved() throws Exception {
        ProductResponse soldOut = findProduct("Künefe");
        mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": 2, \"items\": [{\"productId\": %d, \"quantity\": 1}]}".formatted(soldOut.id())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.details[0]", containsString("Künefe")));
        assertThat(findProduct("Künefe").stockQuantity()).isZero();
    }

    @Test
    void orderRequestValidationAndOwnershipRules() throws Exception {
        ProductResponse coffee = findProduct("Türk Kahvesi");
        String body = "{\"items\": [{\"productId\": %d, \"quantity\": 1}]}".formatted(coffee.id());

        // Idempotency-Key başlığı zorunlu → 400
        mockMvc.perform(post("/api/orders").with(bearer(TABLE_2))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Idempotency-Key")));

        // Müşteri başka masa adına sipariş veremez → 404
        mockMvc.perform(post("/api/orders").with(bearer(TABLE_2))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": 1, \"items\": [{\"productId\": %d, \"quantity\": 1}]}".formatted(coffee.id())))
                .andExpect(status().isNotFound());

        // Garson kendisine atanmamış masaya sipariş açamaz → 404 (masa 4, garson2'nin)
        mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": 4, \"items\": [{\"productId\": %d, \"quantity\": 1}]}".formatted(coffee.id())))
                .andExpect(status().isNotFound());

        // Mutfak sipariş fiyatlarını, adisyonları ve ürün stoklarını göremez
        mockMvc.perform(get("/api/orders").with(bearer(KITCHEN))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/bills").with(bearer(KITCHEN))).andExpect(status().isForbidden());
    }

    @Test
    void deletedOrderIsRemovedFromDatabaseAndStockIsRestored() throws Exception {
        ProductResponse lemonade = findProduct("Limonata");
        String table = mockMvc.perform(post("/api/tables").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableNumber\": 3101, \"capacity\": 2, \"waiterSub\": \"%s\"}".formatted(TestJwt.sub(2))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long tableId = ((Number) JsonPath.read(table, "$.table.id")).longValue();

        String created = mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": %d, \"items\": [{\"productId\": %d, \"quantity\": 3}]}"
                                .formatted(tableId, lemonade.id())))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        long orderId = ((Number) JsonPath.read(created, "$.id")).longValue();
        long billId = ((Number) JsonPath.read(created, "$.billId")).longValue();
        assertThat(findProduct("Limonata").stockQuantity()).isEqualTo(lemonade.stockQuantity() - 3);

        // Başka garson silemez (404); masanın garsonu siler (204)
        mockMvc.perform(delete("/api/orders/{id}", orderId).with(bearer(WAITER_2)))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/orders/{id}", orderId).with(bearer(WAITER_1)))
                .andExpect(status().isNoContent());

        // Kayıt veritabanından gerçekten silindi: API 404 döner, Repository de bulamaz; stok iade edildi
        mockMvc.perform(get("/api/orders/{id}", orderId).with(bearer(WAITER_1)))
                .andExpect(status().isNotFound());
        assertThat(orderRepository.findById(orderId)).isEmpty();
        assertThat(findProduct("Limonata").stockQuantity()).isEqualTo(lemonade.stockQuantity());
        // Adisyonda başka sipariş ve ödeme kalmadığı için boş adisyon da silindi
        assertThat(billRepository.findById(billId)).isEmpty();
    }

    private ProductResponse findProduct(String name) {
        return testAuth.runAs(TestUsers.ADMIN, () -> productService.findAll(null, null)).stream()
                .filter(product -> product.name().equals(name))
                .findFirst()
                .orElseThrow();
    }
}
