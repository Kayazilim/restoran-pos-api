package com.restoran.pos.validation;

import com.restoran.pos.exception.ApiFieldError;
import com.restoran.pos.exception.FieldValidationException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.List;

/**
 * Tüm PATCH uçlarında (@PatchMapping + record gövde) açıkça {@code null} gönderilen alanı reddeder.
 * Record'a çevrildikten sonra "gönderilmedi" ile "null gönderildi" ayırt edilemediği için gövde önce ağaç
 * olarak okunur. Bilinmeyen alanlar ve bozuk JSON olağan dönüştürücüye bırakılır.
 */
@RestControllerAdvice
public class PatchNullBodyAdvice extends RequestBodyAdviceAdapter {

    private static final String MESSAGE = "null olamaz; alanı temizlemek için PUT kullanın";

    private final ObjectMapper objectMapper;

    public PatchNullBodyAdvice(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(MethodParameter methodParameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return methodParameter.hasMethodAnnotation(PatchMapping.class) && methodParameter.getParameterType().isRecord();
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        byte[] body = inputMessage.getBody().readAllBytes();
        rejectExplicitNulls(body, parameter.getParameterType());
        return new HttpInputMessage() {
            @Override
            public InputStream getBody() {
                return new ByteArrayInputStream(body);
            }

            @Override
            public HttpHeaders getHeaders() {
                return inputMessage.getHeaders();
            }
        };
    }

    private void rejectExplicitNulls(byte[] body, Class<?> recordType) {
        JsonNode tree;
        try {
            tree = objectMapper.readTree(body);
        } catch (JacksonException ex) {
            return;
        }
        List<ApiFieldError> errors = Arrays.stream(recordType.getRecordComponents())
                .map(RecordComponent::getName)
                .filter(name -> tree.has(name) && tree.get(name).isNull())
                .map(name -> new ApiFieldError(name, MESSAGE))
                .toList();
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
    }
}
