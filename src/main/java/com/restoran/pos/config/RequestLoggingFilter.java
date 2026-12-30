package com.restoran.pos.config;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/**
 * Her istek için tek satır günlük ve izleme kimliği (X-Request-Id → MDC "requestId"). Güvenlik zincirinden önce
 * çalışır; sorgu dizgesi, başlık ve gövde yazılmaz. Asenkron (SSE) isteklerin satırı bağlantı kapanınca yazılır.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestLoggingFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(RequestLoggingFilter.class);
    private static final String HEADER = "X-Request-Id";
    private static final String MDC_KEY = "requestId";
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9-]{8,64}");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String incoming = request.getHeader(HEADER);
        String requestId = incoming != null && VALID_ID.matcher(incoming).matches()
                ? incoming : UUID.randomUUID().toString();
        long start = System.nanoTime();
        MDC.put(MDC_KEY, requestId);
        response.setHeader(HEADER, requestId);
        boolean completed = false;
        try {
            chain.doFilter(request, response);
            completed = true;
        } finally {
            if (completed && request.isAsyncStarted()) {
                request.getAsyncContext().addListener(new CompletionLogger(request, response, requestId, start));
            } else {
                write(request, completed ? response.getStatus() : 500, start);
            }
            MDC.remove(MDC_KEY);
        }
    }

    private static void write(HttpServletRequest request, int status, long start) {
        log.info("{} {} durum={} süre={}ms requestId={}", request.getMethod(), request.getRequestURI(), status,
                TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start), MDC.get(MDC_KEY));
    }

    private record CompletionLogger(HttpServletRequest request, HttpServletResponse response, String requestId,
                                    long start) implements AsyncListener {

        @Override
        public void onComplete(AsyncEvent event) {
            MDC.put(MDC_KEY, requestId);
            try {
                write(request, response.getStatus(), start);
            } finally {
                MDC.remove(MDC_KEY);
            }
        }

        @Override
        public void onTimeout(AsyncEvent event) {
            // Satır onComplete'te yazılır.
        }

        @Override
        public void onError(AsyncEvent event) {
            // Satır onComplete'te yazılır.
        }

        @Override
        public void onStartAsync(AsyncEvent event) {
            event.getAsyncContext().addListener(this);
        }
    }
}
