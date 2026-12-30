package com.restoran.kimlik.exception;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * Tüm hataları ortak {@link ApiError} gövdesine çevirir; güvenlik filtresindeki 401/403 de buraya yönlendirilir.
 * İç hata ayrıntıları (ayrıştırıcı/veritabanı mesajları, yığın izi) yanıta yazılmaz.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(PosException.class)
    public ResponseEntity<ApiError> handlePosException(PosException ex, HttpServletRequest request) {
        return build(ex.getStatus(), ex.getMessage(), List.of(), ex.getDetails(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiError.FieldError> errors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiError.FieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        return handleFieldValidation(new FieldValidationException(errors), request);
    }

    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<ApiError> handleFieldValidation(FieldValidationException ex, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, ex.getMessage(), ex.getFieldErrors(), List.of(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpServletRequest request) {
        return simple(HttpStatus.BAD_REQUEST,
                "İstek gövdesi okunamadı: JSON biçimi veya alan değerlerinden biri geçersiz.", request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                       HttpServletRequest request) {
        return simple(HttpStatus.BAD_REQUEST, "'" + ex.getName() + "' parametresi için geçersiz değer.", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                             HttpServletRequest request) {
        return simple(HttpStatus.METHOD_NOT_ALLOWED, "Bu adres " + ex.getMethod() + " metodunu desteklemiyor.", request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaType(HttpServletRequest request) {
        return simple(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Desteklenmeyen içerik tipi; 'application/json' kullanın.", request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(HttpServletRequest request) {
        return simple(HttpStatus.NOT_FOUND, "İstenen adres bulunamadı: " + request.getRequestURI(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        String message = switch (ex) {
            case BadCredentialsException badCredentials ->
                    "Kullanıcı adı veya parola hatalı.";
            case InsufficientAuthenticationException insufficient ->
                    "Bu kaynağa erişmek için geçerli bir Bearer token gerekiyor.";
            default -> "Token geçersiz veya süresi dolmuş.";
        };
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        return build(HttpStatus.UNAUTHORIZED, message, List.of(), List.of(), request, headers);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(HttpServletRequest request) {
        return simple(HttpStatus.FORBIDDEN, "Bu işlem için yetkiniz yok (rolünüz bu uç noktaya erişemez).", request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(HttpServletRequest request) {
        log.warn("Veri bütünlüğü ihlali: {} {}", request.getMethod(), request.getRequestURI());
        return simple(HttpStatus.CONFLICT,
                "İşlem veri bütünlüğü kuralını ihlal ediyor (tekrarlanan benzersiz değer veya ilişkili kayıt).", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Beklenmeyen hata: {} {}", request.getMethod(), request.getRequestURI(), ex);
        return simple(HttpStatus.INTERNAL_SERVER_ERROR,
                "Beklenmeyen bir hata oluştu; lütfen daha sonra tekrar deneyin.", request);
    }

    private ResponseEntity<ApiError> simple(HttpStatus status, String message, HttpServletRequest request) {
        return build(status, message, List.of(), List.of(), request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, List<ApiError.FieldError> fieldErrors,
                                           List<String> details, HttpServletRequest request) {
        return build(status, message, fieldErrors, details, request, new HttpHeaders());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, List<ApiError.FieldError> fieldErrors,
                                           List<String> details, HttpServletRequest request, HttpHeaders headers) {
        headers.setContentType(MediaType.APPLICATION_JSON);
        ApiError body = new ApiError(Instant.now(clock), status.value(), status.getReasonPhrase(), message,
                request.getRequestURI(), MDC.get("requestId"), fieldErrors, details);
        return new ResponseEntity<>(body, headers, status);
    }
}
