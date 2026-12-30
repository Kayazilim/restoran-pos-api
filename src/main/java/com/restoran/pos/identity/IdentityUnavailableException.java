package com.restoran.pos.identity;

import com.restoran.pos.exception.PosException;
import org.springframework.http.HttpStatus;

/** Kimlik servisine ulaşılamadığında veya beklenmeyen yanıt verdiğinde (503). */
public class IdentityUnavailableException extends PosException {

    public IdentityUnavailableException() {
        super("Kimlik servisine ulaşılamıyor; işlem yapılmadı. Lütfen daha sonra tekrar deneyin.");
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.SERVICE_UNAVAILABLE;
    }
}
