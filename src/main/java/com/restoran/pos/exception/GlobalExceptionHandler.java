package com.restoran.pos.exception;

import jakarta.persistence.LockTimeoutException;
import jakarta.persistence.OptimisticLockException;
import jakarta.persistence.PessimisticLockException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.util.ClassUtils;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;

import java.time.Clock;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Tüm hataların tek merkezden yönetildiği sınıf. Her hata, durum kodu ile tutarlı
 * {@link ApiError} gövdesiyle döner. Güvenlik filtresindeki 401/403 hataları da
 * (RestAuthenticationEntryPoint ve RestAccessDeniedHandler üzerinden) buraya yönlendirilir.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String BEARER_CHALLENGE = "Bearer";

    private final Clock clock;

    public GlobalExceptionHandler(Clock clock) {
        this.clock = clock;
    }

    @ExceptionHandler(PosException.class)
    public ResponseEntity<ApiError> handlePosException(PosException ex, HttpServletRequest request) {
        if (ex.getStatus() == HttpStatus.FORBIDDEN) {
            logDenied(HttpStatus.FORBIDDEN, ex, request);
        }
        return build(ex.getStatus(), ex.getMessage(), ex.getDetails(), request);
    }

    @ExceptionHandler(FieldValidationException.class)
    public ResponseEntity<ApiError> handleFieldValidation(FieldValidationException ex, HttpServletRequest request) {
        return buildFieldErrors(ex.getMessage(), ex.getFieldErrors(), List.of(), request);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        List<ApiFieldError> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(error -> new ApiFieldError(error.getField(), error.getDefaultMessage()))
                .toList();
        List<String> details = ex.getBindingResult().getGlobalErrors().stream()
                .map(MessageSourceResolvable::getDefaultMessage)
                .filter(Objects::nonNull)
                .toList();
        return buildFieldErrors("İstek doğrulanamadı; lütfen alanları kontrol edin.", fieldErrors, details, request);
    }

    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiError> handleMethodValidation(HandlerMethodValidationException ex,
                                                           HttpServletRequest request) {
        List<ApiFieldError> fieldErrors = ex.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream().map(error -> new ApiFieldError(
                        error instanceof FieldError fieldError
                                ? fieldError.getField() : result.getMethodParameter().getParameterName(),
                        error.getDefaultMessage())))
                .toList();
        return buildFieldErrors("İstek parametreleri doğrulanamadı.", fieldErrors, List.of(), request);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ApiError> handleConstraintViolation(ConstraintViolationException ex,
                                                              HttpServletRequest request) {
        List<ApiFieldError> fieldErrors = ex.getConstraintViolations().stream()
                .map(violation -> new ApiFieldError(violation.getPropertyPath().toString(), violation.getMessage()))
                .toList();
        return buildFieldErrors("İstek doğrulanamadı.", fieldErrors, List.of(), request);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> handleUnreadableBody(HttpMessageNotReadableException ex,
                                                         HttpServletRequest request) {
        // Ayrıştırıcının ham mesajı iç sınıf adları içerdiği için istemciye aktarılmaz.
        MismatchedInputException mismatch = findCause(ex, MismatchedInputException.class);
        if (mismatch instanceof InvalidFormatException invalidValue) {
            String message = invalidValueMessage(invalidValue);
            return buildFieldErrors(message, List.of(new ApiFieldError(fieldPath(invalidValue), message)),
                    List.of(), request);
        }
        List<ApiFieldError> fieldErrors = mismatch == null || mismatch.getPath().isEmpty() ? List.of()
                : List.of(new ApiFieldError(fieldPath(mismatch), "Değerin türü geçersiz"));
        return buildFieldErrors("İstek gövdesi okunamadı: JSON biçimi veya alan değerlerinden biri geçersiz.",
                fieldErrors, List.of(), request);
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> handleTypeMismatch(MethodArgumentTypeMismatchException ex,
                                                       HttpServletRequest request) {
        String message = "'" + ex.getName() + "' parametresi için geçersiz değer: '" + ex.getValue() + "'";
        return buildFieldErrors(message, List.of(new ApiFieldError(ex.getName(), message)), List.of(), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiError> handleMissingParameter(MissingServletRequestParameterException ex,
                                                           HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST,
                "'" + ex.getParameterName() + "' parametresi zorunludur.", List.of(), request);
    }

    @ExceptionHandler(MissingRequestHeaderException.class)
    public ResponseEntity<ApiError> handleMissingHeader(MissingRequestHeaderException ex,
                                                        HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, "'" + ex.getHeaderName() + "' başlığı zorunludur.", List.of(), request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiError> handleMethodNotSupported(HttpRequestMethodNotSupportedException ex,
                                                             HttpServletRequest request) {
        return build(HttpStatus.METHOD_NOT_ALLOWED,
                "Bu adres " + ex.getMethod() + " metodunu desteklemiyor.", List.of(), request);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ApiError> handleMediaTypeNotSupported(HttpMediaTypeNotSupportedException ex,
                                                                HttpServletRequest request) {
        return build(HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Desteklenmeyen içerik tipi; 'application/json' kullanın.", List.of(), request);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ApiError> handleNoResource(HttpServletRequest request) {
        String path = request.getRequestURI();
        String message = "İstenen adres bulunamadı: " + path;
        if (path.length() > 1 && path.endsWith("/")) {
            // Spring 7 sondaki '/' işaretini eşlemez (/api/products/ ≠ /api/products); elle yazılan isteklerde sık görülür.
            message += " (adresin sonundaki '/' işaretini kaldırıp tekrar deneyin)";
        }
        return build(HttpStatus.NOT_FOUND, message, List.of(), request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiError> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        if (ex instanceof AuthenticationServiceException) {
            logDenied(HttpStatus.SERVICE_UNAVAILABLE, ex, request);
            // Token doğrulanamadı çünkü imza anahtarları alınamadı: istemcinin değil, altyapının hatası.
            return build(HttpStatus.SERVICE_UNAVAILABLE,
                    "Kimlik doğrulama şu anda yapılamıyor; kimlik servisine ulaşılamıyor.", List.of(), request);
        }
        logDenied(HttpStatus.UNAUTHORIZED, ex, request);
        String message = switch (ex) {
            case OAuth2AuthenticationException invalidToken ->
                    "Erişim anahtarı geçersiz veya süresi dolmuş; lütfen yeniden giriş yapın.";
            case InsufficientAuthenticationException insufficient ->
                    "Bu kaynağa erişmek için 'Authorization: Bearer <token>' başlığı gerekiyor.";
            default -> "Kimlik doğrulaması başarısız.";
        };
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.WWW_AUTHENTICATE, BEARER_CHALLENGE);
        return build(HttpStatus.UNAUTHORIZED, message, List.of(), request, headers);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiError> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        logDenied(HttpStatus.FORBIDDEN, ex, request);
        return build(HttpStatus.FORBIDDEN,
                "Bu işlem için yetkiniz yok (rolünüz bu uç noktaya erişemez).", List.of(), request);
    }

    /** 401/403 (ve anahtar alınamadığında 503) reddi: yalnız metot, yol, sebep sınıfı ve varsa kullanıcı kimliği; token asla yazılmaz. */
    private static void logDenied(HttpStatus status, Exception ex, HttpServletRequest request) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        log.warn("{} reddedildi: {} {} sebep={} sub={}", status.value(), request.getMethod(), request.getRequestURI(),
                ex.getClass().getSimpleName(), authentication == null ? "-" : authentication.getName());
    }

    @ExceptionHandler({OptimisticLockingFailureException.class, OptimisticLockException.class})
    public ResponseEntity<ApiError> handleOptimisticLock(RuntimeException ex, HttpServletRequest request) {
        return build(HttpStatus.CONFLICT,
                "Kayıt eşzamanlı olarak başka bir işlem tarafından değiştirildi; lütfen güncel veriyle tekrar deneyin.",
                List.of(), request);
    }

    @ExceptionHandler({PessimisticLockingFailureException.class, PessimisticLockException.class,
            LockTimeoutException.class})
    public ResponseEntity<ApiError> handlePessimisticLock(RuntimeException ex, HttpServletRequest request) {
        log.warn("Kilit beklenirken zaman aşımı/çakışma: {} {}", request.getMethod(), request.getRequestURI());
        return build(HttpStatus.CONFLICT,
                "Kayıt şu anda başka bir işlem tarafından kullanılıyor; lütfen birkaç saniye sonra tekrar deneyin.",
                List.of(), request);
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        // Veritabanı mesajı çakışan değeri içerebildiği için yalnız kısıt adı / hata sınıfı yazılır.
        var violation = findCause(ex, org.hibernate.exception.ConstraintViolationException.class);
        log.warn("Veri bütünlüğü ihlali: kısıt={} sınıf={}",
                violation != null ? violation.getConstraintName() : "-",
                NestedExceptionUtils.getMostSpecificCause(ex).getClass().getSimpleName());
        return build(HttpStatus.CONFLICT,
                "İşlem veri bütünlüğü kuralını ihlal ediyor (tekrarlanan benzersiz değer veya ilişkili kayıt).",
                List.of(), request);
    }

    @ExceptionHandler(AsyncRequestTimeoutException.class)
    @ResponseStatus(HttpStatus.SERVICE_UNAVAILABLE)
    public void handleAsyncTimeout() {
        // SSE bağlantısı zaman aşımına uğradı; istemci yeniden bağlanır. Akış zaten başladığı için gövde yazılmaz.
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> handleUnexpected(Exception ex, HttpServletRequest request) {
        log.error("Beklenmeyen hata: {} {}", request.getMethod(), request.getRequestURI(), ex);
        return build(HttpStatus.INTERNAL_SERVER_ERROR,
                "Beklenmeyen bir hata oluştu; lütfen daha sonra tekrar deneyin.", List.of(), request);
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, List<String> details,
                                           HttpServletRequest request) {
        return build(status, message, details, request, new HttpHeaders());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, List<String> details,
                                           HttpServletRequest request, HttpHeaders headers) {
        return build(status, message, List.of(), details, request, headers);
    }

    private ResponseEntity<ApiError> buildFieldErrors(String message, List<ApiFieldError> fieldErrors,
                                                      List<String> details, HttpServletRequest request) {
        return build(HttpStatus.BAD_REQUEST, message, fieldErrors, details, request, new HttpHeaders());
    }

    private ResponseEntity<ApiError> build(HttpStatus status, String message, List<ApiFieldError> fieldErrors,
                                           List<String> details, HttpServletRequest request, HttpHeaders headers) {
        // İçerik tipi sabitlenir; SSE gibi farklı Accept başlığı taşıyan isteklerde de hata JSON döner.
        headers.setContentType(MediaType.APPLICATION_JSON);
        ApiError body = new ApiError(Instant.now(clock), status.value(), status.getReasonPhrase(),
                message, request.getRequestURI(), MDC.get("requestId"), fieldErrors, details);
        return new ResponseEntity<>(body, headers, status);
    }

    /** Ör. {"status": "HAZIR"} → "'status' alanı için geçersiz değer: 'HAZIR'. Geçerli değerler: ..." */
    private static String invalidValueMessage(InvalidFormatException ex) {
        String message = "'" + fieldPath(ex) + "' alanı için geçersiz değer: '" + ex.getValue() + "'.";
        Class<?> targetType = ex.getTargetType() == null ? null : ClassUtils.resolvePrimitiveIfNecessary(ex.getTargetType());
        if (targetType == null) {
            return message;
        }
        if (targetType.isEnum()) {
            return message + " Geçerli değerler: " + Arrays.stream(targetType.getEnumConstants())
                    .map(String::valueOf)
                    .collect(Collectors.joining(", ")) + ".";
        }
        if (Number.class.isAssignableFrom(targetType)) {
            return message + " Sayısal bir değer bekleniyor.";
        }
        if (Boolean.class.equals(targetType)) {
            return message + " true veya false bekleniyor.";
        }
        return message;
    }

    /** Jackson'ın alan yolunu okunur hale getirir: items → [0] → productId = "items[0].productId". */
    private static String fieldPath(JacksonException ex) {
        StringBuilder path = new StringBuilder();
        for (JacksonException.Reference reference : ex.getPath()) {
            if (reference.getPropertyName() != null) {
                if (!path.isEmpty()) {
                    path.append('.');
                }
                path.append(reference.getPropertyName());
            } else if (reference.getIndex() >= 0) {
                path.append('[').append(reference.getIndex()).append(']');
            }
        }
        return path.isEmpty() ? "gövde" : path.toString();
    }

    private static <T extends Throwable> T findCause(Throwable ex, Class<T> type) {
        for (Throwable current = ex; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return type.cast(current);
            }
        }
        return null;
    }
}
