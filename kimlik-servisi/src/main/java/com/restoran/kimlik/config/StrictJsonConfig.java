package com.restoran.kimlik.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.cfg.CoercionAction;
import tools.jackson.databind.cfg.CoercionInputShape;
import tools.jackson.databind.type.LogicalType;

import java.util.List;

/**
 * JSON okumada sessiz tür dönüşümlerini kapatır: varsayılanda {@code ""} null'a (PATCH'te "gönderilmedi"
 * anlamına gelirdi), {@code 1.7} ise 1'e çevrilir. Bu tür değerler doğrulama hatası (400) olmalıdır.
 */
@Configuration
public class StrictJsonConfig {

    private static final List<LogicalType> SCALARS = List.of(
            LogicalType.Integer, LogicalType.Float, LogicalType.Boolean, LogicalType.Enum, LogicalType.DateTime);

    @Bean
    public JsonMapperBuilderCustomizer strictScalars() {
        return builder -> {
            SCALARS.forEach(type -> builder.withCoercionConfig(type, config -> config
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail)));
            builder.withCoercionConfig(LogicalType.Integer,
                    config -> config.setCoercion(CoercionInputShape.Float, CoercionAction.Fail));
            builder.withCoercionConfig(LogicalType.Boolean,
                    config -> config.setCoercion(CoercionInputShape.Integer, CoercionAction.Fail));
        };
    }
}
