package com.restoran.pos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Gerçek Ollama yapılandırması, kapalı bir adresle: uygulama açılır, model istemeyen uçlar çalışır.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:no_ollama_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.ai.model.chat=ollama",
        "spring.ai.model.embedding=ollama",
        "spring.ai.ollama.base-url=http://127.0.0.1:1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AssistantWithoutOllamaTest {

    private final MockMvc mockMvc;

    @Autowired
    AssistantWithoutOllamaTest(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    @Test
    void applicationWorksAndAiEndpointsReturn503() throws Exception {
        mockMvc.perform(get("/api/knowledge-documents")
                        .with(httpBasic(TestUsers.ADMIN, TestUsers.ADMIN_PASSWORD)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/assistant/questions")
                        .with(httpBasic(TestUsers.WAITER_1, TestUsers.WAITER_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Sütlaçta süt var mı?\"}"))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(post("/api/assistant/index")
                        .with(httpBasic(TestUsers.ADMIN, TestUsers.ADMIN_PASSWORD)))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(post("/api/assistant/search")
                        .with(httpBasic(TestUsers.WAITER_1, TestUsers.WAITER_PASSWORD))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"Sütlaç\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answerable").value(true));
    }
}
