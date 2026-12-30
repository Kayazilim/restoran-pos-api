package com.restoran.kimlik.web;

import com.restoran.kimlik.exception.ApiError;
import com.restoran.kimlik.exception.FieldValidationException;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;
import java.util.List;

/**
 * PATCH'te "alan gönderilmedi" (değişmez) ile "alan açıkça null gönderildi" (400) ayrımını yapar; DTO'ya
 * çevrildikten sonra ikisi ayırt edilemediği için ham JSON'a bakılır.
 */
@ControllerAdvice
public class PatchNullRejectingAdvice extends RequestBodyAdviceAdapter {

    private final ObjectMapper objectMapper;

    public PatchNullRejectingAdvice(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean supports(MethodParameter methodParameter, Type targetType,
                            Class<? extends HttpMessageConverter<?>> converterType) {
        return methodParameter.hasMethodAnnotation(PatchMapping.class);
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage inputMessage, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converterType) throws IOException {
        byte[] body = inputMessage.getBody().readAllBytes();
        rejectExplicitNulls(body);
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

    private void rejectExplicitNulls(byte[] body) {
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (JacksonException ex) {
            return; // bozuk JSON'u asıl dönüştürücü 400 ile bildirir
        }
        List<ApiError.FieldError> errors = root.properties().stream()
                .filter(entry -> entry.getValue().isNull())
                .map(entry -> new ApiError.FieldError(entry.getKey(), "null olamaz; değiştirmeyecekseniz göndermeyin"))
                .toList();
        if (!errors.isEmpty()) {
            throw new FieldValidationException(errors);
        }
    }
}
