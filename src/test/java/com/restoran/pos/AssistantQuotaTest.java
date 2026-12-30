package com.restoran.pos;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.assertj.core.api.Assertions.assertThat;
import static com.restoran.pos.TestJwt.bearer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:quota_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "pos.assistant.similarity-threshold=0.05",
        "pos.ai.requests-per-minute=2"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({FakeAiModels.class, TestSecurityConfig.class})
class AssistantQuotaTest {

    private final MockMvc mockMvc;
    private final FakeAiModels.FakeChatModel chatModel;

    @Autowired
    AssistantQuotaTest(MockMvc mockMvc, FakeAiModels.FakeChatModel chatModel) {
        this.mockMvc = mockMvc;
        this.chatModel = chatModel;
    }

    @Test
    void exceedingQuotaReturns429WithoutCallingModel() throws Exception {
        ask(TestUsers.WAITER_1).andExpect(status().isOk());
        ask(TestUsers.WAITER_1).andExpect(status().isOk());
        assertThat(chatModel.prompts).hasSize(2);

        ask(TestUsers.WAITER_1)
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        assertThat(chatModel.prompts).hasSize(2);

        // Kota kullanıcı başınadır.
        ask(TestUsers.WAITER_2).andExpect(status().isOk());
    }

    private ResultActions ask(String user) throws Exception {
        return mockMvc.perform(post("/api/assistant/questions").with(bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"question\": \"Sütlaç alerjenleri neler?\"}"));
    }
}
