package com.restoran.pos.dto.review;

import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.entity.ReviewCategory;
import com.restoran.pos.entity.ReviewSentiment;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Sipariş yorumu; analiz alanları yalnız yapay zeka analizi yapıldıysa dolu olur")
public record ReviewResponse(
        @Schema(example = "3") Long id,
        @Schema(example = "15") Long orderId,
        @Schema(example = "1") Integer tableNumber,
        @Schema(example = "4") Integer rating,
        String comment,
        @Schema(example = "masa-1") String createdBy,
        ReviewSentiment sentiment,
        ReviewCategory category,
        @Schema(example = "Lezzet beğenildi, servis yavaş bulundu.") String summary,
        Instant analyzedAt,
        Long version,
        Instant createdAt,
        Instant updatedAt) {

    public static ReviewResponse from(OrderReview review) {
        return new ReviewResponse(review.getId(), review.getOrder().getId(),
                review.getOrder().getTable().getTableNumber(), review.getRating(), review.getComment(),
                review.getOwnerName(), review.getSentiment(), review.getCategory(), review.getSummary(),
                review.getAnalyzedAt(), review.getVersion(), review.getCreatedAt(), review.getUpdatedAt());
    }
}
