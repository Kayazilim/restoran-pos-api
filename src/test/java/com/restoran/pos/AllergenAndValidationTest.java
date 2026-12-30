package com.restoran.pos;

import com.jayway.jsonpath.JsonPath;
import com.restoran.pos.repository.AllergenRepository;
import com.restoran.pos.repository.ProductRepository;
import com.restoran.pos.entity.Allergen;
import com.restoran.pos.entity.Product;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.UUID;

import static com.restoran.pos.TestUsers.ADMIN;
import static com.restoran.pos.TestUsers.WAITER_1;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static com.restoran.pos.TestJwt.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Alerjen ilişkisi (çoktan çoğa), indirimli fiyat, PATCH/boşluk/sınır kuralları ve fieldErrors biçimi.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestSecurityConfig.class)
class AllergenAndValidationTest {

    private final MockMvc mockMvc;
    private final ProductRepository productRepository;
    private final AllergenRepository allergenRepository;
    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transaction;

    @Autowired
    AllergenAndValidationTest(MockMvc mockMvc, ProductRepository productRepository,
                              AllergenRepository allergenRepository, JdbcTemplate jdbcTemplate,
                              PlatformTransactionManager transactionManager) {
        this.mockMvc = mockMvc;
        this.productRepository = productRepository;
        this.allergenRepository = allergenRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.transaction = new TransactionTemplate(transactionManager);
    }

    @Test
    void relationStaysConsistentOnBothSides() throws Exception {
        long productId = createProduct("\"allergens\": [\"süt\"]");
        long allergenId = createAllergen();

        transaction.executeWithoutResult(status -> {
            Product product = productRepository.findById(productId).orElseThrow();
            Allergen allergen = allergenRepository.findById(allergenId).orElseThrow();
            product.addAllergen(allergen);
            assertThat(product.getAllergens()).contains(allergen);
            assertThat(allergen.getProducts()).contains(product);
            product.removeAllergen(allergen);
            assertThat(product.getAllergens()).doesNotContain(allergen);
            assertThat(allergen.getProducts()).doesNotContain(product);
            product.replaceAllergens(java.util.List.of(allergen));
            assertThat(product.getAllergens()).containsExactly(allergen);
            assertThat(allergen.getProducts()).contains(product);
        });
        assertThat(links("allergen_id", allergenId)).isEqualTo(1);
    }

    @Test
    void deletingAllergenOrProductRemovesOnlyJoinRows() throws Exception {
        long allergenId = createAllergen();
        long productId = createProduct("\"allergens\": []");
        long otherId = createProduct("\"allergens\": []");
        perform(put("/api/products/{p}/allergens/{a}", productId, allergenId), null).andExpect(status().isOk());
        perform(put("/api/products/{p}/allergens/{a}", productId, allergenId), null).andExpect(status().isOk());
        perform(put("/api/products/{p}/allergens/{a}", otherId, allergenId), null).andExpect(status().isOk());
        perform(get("/api/products/{p}/allergens", productId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(allergenId));
        assertThat(links("allergen_id", allergenId)).isEqualTo(2);

        // Ürün silinince alerjen korunur
        perform(delete("/api/products/{p}", otherId), null).andExpect(status().isNoContent());
        perform(get("/api/allergens/{a}", allergenId), null).andExpect(status().isOk());
        assertThat(links("allergen_id", allergenId)).isEqualTo(1);

        // Alerjen silinince ürün korunur
        perform(delete("/api/allergens/{a}", allergenId), null).andExpect(status().isNoContent());
        perform(get("/api/products/{p}", productId), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.allergens").isEmpty());
        assertThat(links("allergen_id", allergenId)).isZero();
        perform(get("/api/allergens/{a}", allergenId), null).andExpect(status().isNotFound());
    }

    @Test
    void unlinkNeedsOnlyProductWriteAndAllergenCrudIsGuarded() throws Exception {
        long allergenId = createAllergen();
        long productId = createProduct("\"allergens\": []");
        perform(put("/api/products/{p}/allergens/{a}", productId, allergenId), null).andExpect(status().isOk());
        perform(delete("/api/products/{p}/allergens/{a}", productId, allergenId), null)
                .andExpect(status().isNoContent());
        assertThat(links("product_id", productId)).isZero();
        perform(put("/api/products/{p}/allergens/999999", productId), null).andExpect(status().isNotFound());

        mockMvc.perform(get("/api/allergens").with(bearer(WAITER_1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].name", hasItem("antep fıstığı")));
        mockMvc.perform(delete("/api/allergens/{a}", allergenId).with(bearer(WAITER_1)))
                .andExpect(status().isForbidden());

        String code = "K" + suffix();
        perform(put("/api/allergens/{a}", allergenId), "{\"code\": \"" + code + "\", \"name\": \"ad " + code + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
        perform(patch("/api/allergens/{a}", allergenId), "{\"name\": \"yeni " + code + "\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(code));
        perform(patch("/api/allergens/{a}", allergenId), "{\"code\": \"GLUTEN\"}").andExpect(status().isConflict());
        perform(post("/api/allergens"), "{\"code\": \"kucuk\", \"name\": \"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("code", "name")));
    }

    @Test
    void undefinedAllergenNameIsRejectedWithoutChanges() throws Exception {
        long productId = createProduct("\"allergens\": [\"Süt\", \"süt\"]");
        perform(patch("/api/products/{p}", productId), "{\"price\": 90, \"allergens\": [\"süt\", \"yok böyle\"]}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("allergens[1]"))
                .andExpect(jsonPath("$.fieldErrors[0].message", containsString("yok böyle")));
        perform(get("/api/products/{p}", productId), null)
                .andExpect(jsonPath("$.price").value(100.00))
                .andExpect(jsonPath("$.allergens", contains("süt")));
    }

    @Test
    void discountRuleAppliesToCreatePutAndMergedPatch() throws Exception {
        for (String invalid : new String[]{"0", "-1", "100", "150"}) {
            perform(post("/api/products"), productBody("Geçersiz " + suffix(),
                    "\"allergens\": [], \"discountedPrice\": " + invalid))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("discountedPrice"));
        }
        long productId = createProduct("\"allergens\": [], \"discountedPrice\": 80");
        perform(put("/api/products/{p}", productId), productBody("Ürün " + suffix(),
                "\"allergens\": [], \"active\": true, \"discountedPrice\": 100"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("discountedPrice"));

        // Yalnız fiyat düşürülünce de birleşik kayıt denetlenir; veri değişmez
        for (String body : new String[]{"{\"price\": 80, \"stockQuantity\": 1}", "{\"discountedPrice\": 100}"}) {
            perform(patch("/api/products/{p}", productId), body)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.fieldErrors[0].field").value("discountedPrice"));
        }
        perform(get("/api/products/{p}", productId), null)
                .andExpect(jsonPath("$.price").value(100.00))
                .andExpect(jsonPath("$.discountedPrice").value(80.00))
                .andExpect(jsonPath("$.effectivePrice").value(80.00))
                .andExpect(jsonPath("$.stockQuantity").value(50));
        perform(get("/api/menu/{p}", productId), null).andExpect(jsonPath("$.effectivePrice").value(80.00));

        // PUT ile indirim temizlenir
        perform(put("/api/products/{p}", productId), productBody("Ürün " + suffix(),
                "\"allergens\": [], \"active\": true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effectivePrice").value(100.00));
    }

    @Test
    void orderUsesEffectivePriceAndOldLinesKeepTheirPrice() throws Exception {
        long productId = createProduct("\"allergens\": [], \"discountedPrice\": 75.50");
        String order = mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tableId\": 3, \"items\": [{\"productId\": %d, \"quantity\": 2}]}"
                                .formatted(productId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items[0].unitPrice").value(75.50))
                .andExpect(jsonPath("$.totalAmount").value(151.00))
                .andReturn().getResponse().getContentAsString();
        long orderId = ((Number) JsonPath.read(order, "$.id")).longValue();

        perform(patch("/api/products/{p}", productId), "{\"discountedPrice\": 10}").andExpect(status().isOk());
        perform(get("/api/orders/{o}", orderId), null).andExpect(jsonPath("$.items[0].unitPrice").value(75.50));
        mockMvc.perform(delete("/api/orders/{o}", orderId).with(bearer(WAITER_1)))
                .andExpect(status().isNoContent());
    }

    @Test
    void explicitNullInPatchIsRejected() throws Exception {
        long productId = createProduct("\"allergens\": [\"süt\"], \"description\": \"Açıklama\"");
        // Boş dizge ve kesirli adet sessizce yok sayılmaz veya kırpılmaz.
        for (String body : new String[]{"{\"price\": \"\"}", "{\"stockQuantity\": \"\"}", "{\"active\": \"\"}",
                "{\"stockQuantity\": 1.7}", "{\"active\": 1}"}) {
            perform(patch("/api/products/{p}", productId), body).andExpect(status().isBadRequest());
        }
        perform(patch("/api/products/{p}", productId), "{\"description\": null, \"allergens\": null, \"price\": 5}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder("description", "allergens")))
                .andExpect(jsonPath("$.fieldErrors[0].message")
                        .value("null olamaz; alanı temizlemek için PUT kullanın"));
        perform(get("/api/products/{p}", productId), null)
                .andExpect(jsonPath("$.price").value(100.00))
                .andExpect(jsonPath("$.description").value("Açıklama"));

        // Bilinmeyen alan yok sayılmaya, boş gövde kabul edilmeye devam eder
        perform(patch("/api/products/{p}", productId), "{\"bilinmeyen\": null}").andExpect(status().isOk());
        perform(patch("/api/products/{p}", productId), "{}").andExpect(status().isOk());
        perform(patch("/api/tables/1"), "{\"location\": null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("location"));
    }

    @Test
    void blankTextsAndBoundsAreRejected() throws Exception {
        long productId = createProduct("\"allergens\": []");
        perform(patch("/api/products/{p}", productId), "{\"description\": \"   \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("description"));
        perform(patch("/api/tables/1"), "{\"location\": \" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("location"));
        mockMvc.perform(post("/api/orders").with(bearer(WAITER_1))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON).content(
                "{\"tableId\": -1, \"note\": \" \", \"items\": [{\"productId\": 0, \"quantity\": 21, \"note\": \" \"}]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[*].field", containsInAnyOrder(
                        "tableId", "note", "items[0].productId", "items[0].quantity", "items[0].note")));
    }

    @Test
    void errorModelCarriesRequestIdAndHidesInternalNames() throws Exception {
        perform(post("/api/products").header("X-Request-Id", "test-istek-1234"),
                "{\"name\": \"x\", \"allergens\": \"süt\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.requestId").value("test-istek-1234"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("allergens"))
                .andExpect(jsonPath("$.details").doesNotExist())
                .andExpect(jsonPath("$..*", not(hasItem(containsString("java.")))));
        perform(get("/api/products/abc"), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("id"));
        perform(patch("/api/products/1"), "{\"price\": \"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("price"));
    }

    private long links(String column, long id) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_allergens WHERE " + column + " = ?", Long.class, id);
    }

    private ResultActions perform(MockHttpServletRequestBuilder request, String body) throws Exception {
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        return mockMvc.perform(request.with(bearer(ADMIN)));
    }

    private static String suffix() {
        return UUID.randomUUID().toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
    }

    private static String productBody(String name, String extra) {
        return "{\"name\": \"%s\", \"category\": \"Test\", \"price\": 100, \"stockQuantity\": 50, %s}"
                .formatted(name, extra);
    }

    private long createProduct(String extra) throws Exception {
        return id(perform(post("/api/products"), productBody("Alerjen Test " + UUID.randomUUID(), extra)));
    }

    private long createAllergen() throws Exception {
        String code = "T" + suffix();
        return id(perform(post("/api/allergens"), "{\"code\": \"" + code + "\", \"name\": \"ad " + code + "\"}"));
    }

    private static long id(ResultActions result) throws Exception {
        String body = result.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
