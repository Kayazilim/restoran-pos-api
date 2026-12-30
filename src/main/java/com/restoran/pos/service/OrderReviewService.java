package com.restoran.pos.service;

import com.restoran.pos.dto.review.ReviewPatchRequest;
import com.restoran.pos.dto.review.ReviewRequest;
import com.restoran.pos.dto.review.ReviewResponse;
import com.restoran.pos.entity.ReviewSentiment;
import com.restoran.pos.security.CurrentUser;

import java.util.List;

public interface OrderReviewService {

    List<ReviewResponse> findAll(Integer rating, ReviewSentiment sentiment, CurrentUser user);

    ReviewResponse findById(Long id, CurrentUser user);

    ReviewResponse findByOrderId(Long orderId, CurrentUser user);

    ReviewResponse create(Long orderId, ReviewRequest request, CurrentUser user);

    ReviewResponse update(Long orderId, ReviewRequest request, CurrentUser user);

    ReviewResponse patch(Long orderId, ReviewPatchRequest request, CurrentUser user);

    void delete(Long orderId, CurrentUser user);
}
