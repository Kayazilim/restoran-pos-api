package com.restoran.pos.ai;

import com.restoran.pos.exception.PosException;
import org.springframework.http.HttpStatus;

/**
 * Yapay zeka çağrılarının hataları. Mesajlar sabittir; istem, soru veya model yanıtı içermez.
 */
public class AiException extends PosException {

    private final HttpStatus status;

    protected AiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    /** 502: model yanıtı ayrıştırılamadı veya doğrulanamadı. */
    public static AiException invalidOutput() {
        return new AiException(HttpStatus.BAD_GATEWAY,
                "Yapay zeka modeli geçerli bir yanıt üretemedi; lütfen tekrar deneyin.");
    }

    /** 503: modele ulaşılamıyor veya model indirilmemiş. */
    public static AiException unavailable() {
        return new AiException(HttpStatus.SERVICE_UNAVAILABLE,
                "Yapay zeka modeli şu anda kullanılamıyor (servise ulaşılamıyor veya model indirilmemiş).");
    }

    /** 504: model süresinde yanıt vermedi. */
    public static AiException timeout() {
        return new AiException(HttpStatus.GATEWAY_TIMEOUT,
                "Yapay zeka modeli süresinde yanıt vermedi; lütfen daha sonra tekrar deneyin.");
    }

    @Override
    public HttpStatus getStatus() {
        return status;
    }
}
