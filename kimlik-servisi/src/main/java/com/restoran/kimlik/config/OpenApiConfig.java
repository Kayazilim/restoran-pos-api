package com.restoran.kimlik.config;

import com.restoran.kimlik.exception.ApiError;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** OpenAPI belgesi: Bearer güvenlik şeması ve ortak hata cevapları. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER_SCHEME = "bearerAuth";
    private static final String API_ERROR_REF = "#/components/schemas/ApiError";

    @Bean
    public OpenAPI kimlikOpenApi(@Value("${info.app.version}") String version,
                                 @Value("${info.app.description}") String description) {
        return new OpenAPI()
                .info(new Info()
                        .title("Restoran Kimlik Servisi")
                        .version(version)
                        .description(description + ". Önce POST /auth/login ile token alın, sonra 'Authorize' "
                                + "düğmesine yapıştırın."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    @Bean
    public OpenApiCustomizer standardErrorResponsesCustomizer() {
        return openApi -> {
            ModelConverters.getInstance().readAll(ApiError.class)
                    .forEach((name, schema) -> openApi.getComponents().addSchemas(name, schema));
            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, pathItem) -> pathItem.readOperations().forEach(operation -> {
                ApiResponses responses = operation.getResponses();
                addIfAbsent(responses, "400", "Geçersiz istek");
                if (!"/auth/jwks".equals(path)) {
                    addIfAbsent(responses, "401", "Kimlik doğrulaması yok veya başarısız");
                }
                if (path.startsWith("/api/")) {
                    addIfAbsent(responses, "403", "Gerekli yetki yok");
                    if (path.contains("{")) {
                        addIfAbsent(responses, "404", "Kayıt bulunamadı");
                    }
                    addIfAbsent(responses, "409", "Kaydın mevcut durumuyla çakışma");
                }
            }));
        };
    }

    private static void addIfAbsent(ApiResponses responses, String code, String description) {
        if (responses != null && !responses.containsKey(code)) {
            responses.addApiResponse(code, new ApiResponse()
                    .description(description)
                    .content(new Content().addMediaType("application/json",
                            new MediaType().schema(new Schema<>().$ref(API_ERROR_REF)))));
        }
    }
}
