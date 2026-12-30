package com.restoran.pos.exception;

import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Bean Validation dışında saptanan alan hataları (PATCH null, birleşik kural, tanımsız alerjen) için 400.
 */
public class FieldValidationException extends PosException {

    private static final String DEFAULT_MESSAGE = "İstek doğrulanamadı; lütfen alanları kontrol edin.";

    private final List<ApiFieldError> fieldErrors;

    public FieldValidationException(List<ApiFieldError> fieldErrors) {
        super(DEFAULT_MESSAGE);
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public FieldValidationException(String field, String message) {
        this(List.of(new ApiFieldError(field, message)));
    }

    @Override
    public HttpStatus getStatus() {
        return HttpStatus.BAD_REQUEST;
    }

    public List<ApiFieldError> getFieldErrors() {
        return fieldErrors;
    }
}
