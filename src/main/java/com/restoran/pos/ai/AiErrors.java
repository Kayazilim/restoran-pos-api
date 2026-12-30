package com.restoran.pos.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.net.SocketTimeoutException;
import java.net.http.HttpConnectTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.concurrent.TimeoutException;

/**
 * Sohbet ve embedding çağrılarının altyapı hatalarını 503/504 hatalarına çevirir.
 */
public final class AiErrors {

    private static final Logger log = LoggerFactory.getLogger(AiErrors.class);

    private AiErrors() {
    }

    public static AiException translate(RuntimeException ex) {
        if (ex instanceof AiException ai) {
            return ai;
        }
        Throwable root = ex;
        boolean timedOut = false;
        for (Throwable current = ex; current != null; current = current.getCause()) {
            root = current;
            // Bağlantı kurulamaması "model yok" sayılır; yalnızca yanıt beklerken dolan süre 504'tür.
            if (current instanceof HttpConnectTimeoutException) {
                break;
            }
            if (current instanceof HttpTimeoutException || current instanceof SocketTimeoutException
                    || current instanceof TimeoutException) {
                timedOut = true;
                break;
            }
        }
        // Hata mesajı istek içeriği taşıyabileceğinden yalnızca sınıf adı yazılır.
        log.warn("Yapay zeka çağrısı başarısız: {}", root.getClass().getSimpleName());
        return timedOut ? AiException.timeout() : AiException.unavailable();
    }
}
