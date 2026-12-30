package com.restoran.pos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static com.restoran.pos.TestJwt.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Kimlik servisi kapalıyken uygulama açılır; token doğrulanamadığında 500 değil 503 döner. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jwks_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "pos.jwt.jwks-uri=http://127.0.0.1:1/auth/jwks"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JwksUnavailableTest {

    private final MockMvc mockMvc;

    @Autowired
    JwksUnavailableTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void unreachableJwksGives503WithCommonErrorBody() throws Exception {
        mockMvc.perform(get("/api/menu").with(bearer(TestUsers.ADMIN)))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.path").value("/api/menu"));
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}
