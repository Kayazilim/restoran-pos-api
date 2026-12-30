package com.restoran.pos.service;

import com.restoran.pos.dto.review.ReviewResponse;
import com.restoran.pos.security.CurrentUser;

public interface ReviewAnalysisService {

    ReviewResponse analyze(Long reviewId, CurrentUser user);
}
