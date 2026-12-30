package com.restoran.pos.ai;

import com.restoran.pos.exception.ApiError;
import com.restoran.pos.exception.GlobalExceptionHandler;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Kota hatasına Retry-After başlığını ekler; gövde ortak hata modeliyle aynı yerden üretilir.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AiExceptionHandler {

    private final GlobalExceptionHandler globalExceptionHandler;

    public AiExceptionHandler(GlobalExceptionHandler globalExceptionHandler) {
        this.globalExceptionHandler = globalExceptionHandler;
    }

    @ExceptionHandler(AiQuotaExceededException.class)
    public ResponseEntity<ApiError> handleQuota(AiQuotaExceededException ex, HttpServletRequest request) {
        ResponseEntity<ApiError> response = globalExceptionHandler.handlePosException(ex, request);
        return ResponseEntity.status(response.getStatusCode())
                .headers(response.getHeaders())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.getRetryAfterSeconds()))
                .body(response.getBody());
    }
}
