package com.restoran.pos.ai;

import org.springframework.http.HttpStatus;

/**
 * Kullanıcının dakikalık yapay zeka kotası dolduğunda fırlatılır (429 + Retry-After).
 */
public class AiQuotaExceededException extends AiException {

    private final long retryAfterSeconds;

    public AiQuotaExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS,
                "Dakikalık yapay zeka kullanım sınırına ulaştınız; " + retryAfterSeconds + " saniye sonra tekrar deneyin.");
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
