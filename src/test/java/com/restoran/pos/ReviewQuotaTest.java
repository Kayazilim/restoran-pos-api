package com.restoran.pos;

import com.restoran.pos.entity.Bill;
import com.restoran.pos.entity.CustomerOrder;
import com.restoran.pos.entity.OrderChannel;
import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.repository.BillRepository;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.repository.OrderReviewRepository;
import com.restoran.pos.repository.RestaurantTableRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;

import static com.restoran.pos.TestJwt.bearer;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:review_quota_test;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "pos.ai.requests-per-minute=1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({FakeAiModels.class, TestSecurityConfig.class})
class ReviewQuotaTest {

    private final MockMvc mockMvc;
    private final FakeAiModels.FakeChatModel chatModel;
    private final RestaurantTableRepository tableRepository;
    private final BillRepository billRepository;
    private final OrderRepository orderRepository;
    private final OrderReviewRepository reviewRepository;
    private final PlatformTransactionManager transactionManager;

    @Autowired
    ReviewQuotaTest(MockMvc mockMvc, FakeAiModels.FakeChatModel chatModel, RestaurantTableRepository tableRepository,
                    BillRepository billRepository, OrderRepository orderRepository,
                    OrderReviewRepository reviewRepository, PlatformTransactionManager transactionManager) {
        this.mockMvc = mockMvc;
        this.chatModel = chatModel;
        this.tableRepository = tableRepository;
        this.billRepository = billRepository;
        this.orderRepository = orderRepository;
        this.reviewRepository = reviewRepository;
        this.transactionManager = transactionManager;
    }

    @Test
    void exceedingQuotaReturns429WithoutCallingModel() throws Exception {
        Long reviewId = new TransactionTemplate(transactionManager).execute(status -> {
            var table = tableRepository.findById(1L).orElseThrow();
            Bill bill = billRepository.save(new Bill(table, Instant.now()));
            CustomerOrder order = orderRepository.save(new CustomerOrder(table, bill, TestJwt.sub(101), "masa-1",
                    OrderChannel.QR_MENU, null, "yorum-kota"));
            return reviewRepository.save(new OrderReview(order, 4, "Güzel bir akşamdı.", TestJwt.sub(101), "masa-1"))
                    .getId();
        });
        chatModel.respond(prompt -> "{\"sentiment\": \"POZITIF\", \"category\": \"DIGER\", \"summary\": \"İyi.\"}");

        mockMvc.perform(post("/api/reviews/{id}/analysis", reviewId).with(bearer(TestUsers.ADMIN)))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/reviews/{id}/analysis", reviewId).with(bearer(TestUsers.ADMIN)))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"));
        assertThat(chatModel.prompts).hasSize(1);
    }
}
