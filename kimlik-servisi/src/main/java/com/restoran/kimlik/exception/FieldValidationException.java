package com.restoran.kimlik.exception;

import java.util.List;

/** Alan bazlı doğrulama hatası (400). */
public class FieldValidationException extends RuntimeException {

    private final transient List<ApiError.FieldError> fieldErrors;

    public FieldValidationException(List<ApiError.FieldError> fieldErrors) {
        super("İstek doğrulanamadı; lütfen alanları kontrol edin.");
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public List<ApiError.FieldError> getFieldErrors() {
        return fieldErrors;
    }
}
