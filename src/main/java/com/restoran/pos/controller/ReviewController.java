package com.restoran.pos.controller;

import com.restoran.pos.dto.review.ReviewPatchRequest;
import com.restoran.pos.dto.review.ReviewRequest;
import com.restoran.pos.dto.review.ReviewResponse;
import com.restoran.pos.entity.ReviewSentiment;
import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.service.OrderReviewService;
import com.restoran.pos.service.ReviewAnalysisService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

@RestController
@RequestMapping("/api")
@Tag(name = "Yorumlar", description = "MÜŞTERİ kendi hazır siparişine yorum yazar; GARSON kendi masalarının, "
        + "KASİYER ve YÖNETİCİ tüm yorumları okur; YÖNETİCİ siler ve yapay zeka ile analiz eder")
public class ReviewController {

    private final OrderReviewService reviewService;
    private final ReviewAnalysisService analysisService;

    public ReviewController(OrderReviewService reviewService, ReviewAnalysisService analysisService) {
        this.reviewService = reviewService;
        this.analysisService = analysisService;
    }

    @GetMapping("/reviews")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Operation(summary = "Yorumları listele", description = "Sonuçlar kayıt sahipliğine göre süzülür.")
    public List<ReviewResponse> findAll(
            @Parameter(description = "Puan filtresi", example = "5") @RequestParam(required = false)
            @Min(value = 1, message = "Puan en az 1 olabilir") @Max(value = 5, message = "Puan en fazla 5 olabilir")
            Integer rating,
            @Parameter(description = "Duygu filtresi", example = "POZITIF") @RequestParam(required = false)
            ReviewSentiment sentiment,
            @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return reviewService.findAll(rating, sentiment, user);
    }

    @GetMapping("/reviews/{id}")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Operation(summary = "Kimliğe göre yorum getir")
    public ReviewResponse findById(@PathVariable Long id,
                                   @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return reviewService.findById(id, user);
    }

    @PostMapping("/reviews/{id}/analysis")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_ANALYZE + "')")
    @Operation(summary = "Yorumu yapay zeka ile analiz et",
            description = "Duygu, konu ve kısa özet üretilip kaydedilir. 429 kota, 502 geçersiz model çıktısı, "
                    + "503 model yok, 504 zaman aşımı; bu hatalarda veri değişmez.")
    public ReviewResponse analyze(@PathVariable Long id,
                                  @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return analysisService.analyze(id, user);
    }

    @GetMapping("/orders/{orderId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Operation(summary = "Siparişin yorumunu getir")
    public ReviewResponse findByOrder(@PathVariable Long orderId,
                                      @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return reviewService.findByOrderId(orderId, user);
    }

    @PostMapping("/orders/{orderId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Operation(summary = "Siparişe yorum yaz",
            description = "Yalnız siparişi veren müşteri, sipariş 'Hazır' olduğunda ve bir kez yazabilir.")
    @ApiResponse(responseCode = "201", description = "Yorum oluşturuldu")
    public ResponseEntity<ReviewResponse> create(@PathVariable Long orderId,
                                                 @Valid @RequestBody ReviewRequest request,
                                                 @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        ReviewResponse review = reviewService.create(orderId, request, user);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/reviews/{id}").buildAndExpand(review.id()).toUri();
        return ResponseEntity.created(location).body(review);
    }

    @PutMapping("/orders/{orderId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Operation(summary = "Yorumu tam güncelle (PUT)", description = "Puan veya metin değişirse eski analiz silinir.")
    public ReviewResponse update(@PathVariable Long orderId, @Valid @RequestBody ReviewRequest request,
                                 @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return reviewService.update(orderId, request, user);
    }

    @PatchMapping("/orders/{orderId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Operation(summary = "Yorumu kısmi güncelle (PATCH)", description = "Yalnızca gönderilen alanlar değişir.")
    public ReviewResponse patch(@PathVariable Long orderId, @Valid @RequestBody ReviewPatchRequest request,
                                @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        return reviewService.patch(orderId, request, user);
    }

    @DeleteMapping("/orders/{orderId}/review")
    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_DELETE + "')")
    @Operation(summary = "Yorumu sil", description = "Yorumu yazan veya yönetici silebilir.")
    @ApiResponse(responseCode = "204", description = "Yorum silindi")
    public ResponseEntity<Void> delete(@PathVariable Long orderId,
                                       @Parameter(hidden = true) @AuthenticationPrincipal CurrentUser user) {
        reviewService.delete(orderId, user);
        return ResponseEntity.noContent().build();
    }
}
