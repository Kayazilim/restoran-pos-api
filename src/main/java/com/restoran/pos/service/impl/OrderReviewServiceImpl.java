package com.restoran.pos.service.impl;

import com.restoran.pos.dto.review.ReviewPatchRequest;
import com.restoran.pos.dto.review.ReviewRequest;
import com.restoran.pos.dto.review.ReviewResponse;
import com.restoran.pos.entity.CustomerOrder;
import com.restoran.pos.entity.OrderReview;
import com.restoran.pos.entity.OrderStatus;
import com.restoran.pos.entity.ReviewSentiment;
import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.ForbiddenOperationException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.repository.OrderRepository;
import com.restoran.pos.repository.OrderReviewRepository;
import com.restoran.pos.repository.ReviewSearchCriteria;
import com.restoran.pos.security.AccessPolicy;
import com.restoran.pos.security.CurrentUser;
import com.restoran.pos.security.Permissions;
import com.restoran.pos.service.OrderReviewService;
import com.restoran.pos.util.PatchGuard;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Yorum iş kuralları: yalnız siparişin sahibi olan müşteri, yalnız hazır (son durum) siparişe, sipariş başına bir
 * yorum yazar. Görülmemesi gereken kayıt, var olmayan kayıtla aynı 404 mesajını alır.
 */
@Service
public class OrderReviewServiceImpl implements OrderReviewService {

    private final OrderReviewRepository reviewRepository;
    private final OrderRepository orderRepository;
    private final AccessPolicy accessPolicy;
    private final Clock clock;

    public OrderReviewServiceImpl(OrderReviewRepository reviewRepository,
                                  OrderRepository orderRepository,
                                  AccessPolicy accessPolicy,
                                  Clock clock) {
        this.reviewRepository = reviewRepository;
        this.orderRepository = orderRepository;
        this.accessPolicy = accessPolicy;
        this.clock = clock;
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<ReviewResponse> findAll(Integer rating, ReviewSentiment sentiment, CurrentUser user) {
        ReviewSearchCriteria criteria;
        if (user.isTableBound()) {
            // Masa hesabı paylaşıldığından müşteri yalnız açık adisyondaki kendi yorumlarını görür.
            criteria = new ReviewSearchCriteria(rating, sentiment, user.sub(), user.tableId(), null);
        } else if (accessPolicy.hasAllTablesAccess(user)) {
            criteria = new ReviewSearchCriteria(rating, sentiment, null, null, null);
        } else {
            criteria = new ReviewSearchCriteria(rating, sentiment, null, null, user.sub());
        }
        return reviewRepository.search(criteria).stream().map(ReviewResponse::from).toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public ReviewResponse findById(Long id, CurrentUser user) {
        return ReviewResponse.from(getAccessible(id, user));
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public ReviewResponse findByOrderId(Long orderId, CurrentUser user) {
        return ReviewResponse.from(getByOrderId(orderId, user));
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Override
    @Transactional
    public ReviewResponse create(Long orderId, ReviewRequest request, CurrentUser user) {
        // Sipariş satırı kilitlenir: aynı siparişe eşzamanlı yorum denemeleri sıraya girer. order_id üzerindeki
        // UNIQUE kısıt ikinci güvencedir (ihlali de 409 döner).
        CustomerOrder order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> ResourceNotFoundException.of("Sipariş", orderId));
        accessPolicy.checkOrderAccess(user, order);
        if (!user.sub().equals(order.getOwnerSub())) {
            throw new ForbiddenOperationException("Yalnızca kendi verdiğiniz siparişe yorum yazabilirsiniz.");
        }
        if (order.getStatus() != OrderStatus.READY) {
            throw new ConflictException("Yorum yalnızca hazırlanıp servise çıkmış ('" + OrderStatus.READY.getLabel()
                    + "') siparişe yazılabilir; siparişin durumu: " + order.getStatus().getLabel());
        }
        if (reviewRepository.existsByOrderId(orderId)) {
            throw new ConflictException("Bu siparişe zaten yorum yazılmış.");
        }
        return ReviewResponse.from(reviewRepository.save(
                new OrderReview(order, request.rating(), request.comment(), user.sub(), user.username())));
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Override
    @Transactional
    public ReviewResponse update(Long orderId, ReviewRequest request, CurrentUser user) {
        OrderReview review = getOwn(orderId, user);
        review.revise(request.rating(), request.comment());
        return ReviewResponse.from(reviewRepository.update(review));
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_WRITE + "')")
    @Override
    @Transactional
    public ReviewResponse patch(Long orderId, ReviewPatchRequest request, CurrentUser user) {
        OrderReview review = getOwn(orderId, user);
        PatchGuard.ensureIdUnchanged(review.getId(), request.id());
        review.revise(request.rating() != null ? request.rating() : review.getRating(),
                request.comment() != null ? request.comment() : review.getComment());
        return ReviewResponse.from(reviewRepository.update(review));
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_DELETE + "')")
    @Override
    @Transactional
    public void delete(Long orderId, CurrentUser user) {
        OrderReview review = getByOrderId(orderId, user);
        // Sahibi dışında yalnız tüm masalara erişimi olan (yönetici) silebilir.
        if (!user.sub().equals(review.getOwnerSub()) && !accessPolicy.hasAllTablesAccess(user)) {
            throw new ForbiddenOperationException("Başkasının yorumunu silemezsiniz.");
        }
        reviewRepository.delete(review);
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_ANALYZE + "')")
    @Override
    @Transactional(readOnly = true)
    public AnalysisInput loadForAnalysis(Long id, CurrentUser user) {
        OrderReview review = getAccessible(id, user);
        return new AnalysisInput(review.getRating(), review.getComment(), review.getVersion());
    }

    @PreAuthorize("hasAuthority('" + Permissions.REVIEW_ANALYZE + "')")
    @Override
    @Transactional
    public ReviewResponse saveAnalysis(Long id, Long expectedVersion, AnalysisResult result, CurrentUser user) {
        OrderReview review = getAccessible(id, user);
        if (!review.getVersion().equals(expectedVersion)) {
            throw new ConflictException("Yorum analiz sırasında değiştirildi; lütfen tekrar deneyin.");
        }
        review.applyAnalysis(result.sentiment(), result.category(), result.summary(), Instant.now(clock));
        return ReviewResponse.from(reviewRepository.update(review));
    }

    private OrderReview getAccessible(Long id, CurrentUser user) {
        return reviewRepository.findById(id)
                .filter(review -> accessPolicy.canAccessReview(user, review))
                .orElseThrow(() -> ResourceNotFoundException.of("Yorum", id));
    }

    private OrderReview getOwn(Long orderId, CurrentUser user) {
        OrderReview review = getByOrderId(orderId, user);
        if (!user.sub().equals(review.getOwnerSub())) {
            throw new ForbiddenOperationException("Yorumu yalnızca yazan değiştirebilir.");
        }
        return review;
    }

    /** Önce siparişe erişim (yoksa "sipariş bulunamadı"), sonra yoruma erişim denetlenir. */
    private OrderReview getByOrderId(Long orderId, CurrentUser user) {
        CustomerOrder order = orderRepository.findById(orderId)
                .orElseThrow(() -> ResourceNotFoundException.of("Sipariş", orderId));
        accessPolicy.checkOrderAccess(user, order);
        return reviewRepository.findByOrderId(orderId)
                .filter(review -> accessPolicy.canAccessReview(user, review))
                .orElseThrow(() -> new ResourceNotFoundException("Yorum bulunamadı: orderId=" + orderId));
    }
}
