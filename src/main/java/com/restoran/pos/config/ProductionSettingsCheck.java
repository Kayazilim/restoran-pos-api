package com.restoran.pos.config;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;

import java.util.List;

/**
 * Üretim profilinde zorunlu ayarların varsayılanı yoktur. Biri eksikse uygulama, veri kaynağı kurulmadan önce
 * eksik değişkenlerin adlarını söyleyerek açılışta durur.
 */
@Configuration
@Profile("prod")
public class ProductionSettingsCheck {

    private static final List<String> REQUIRED = List.of("DB_URL", "DB_USERNAME", "DB_PASSWORD",
            "JWT_ISSUER", "JWT_JWKS_URI", "IDENTITY_BASE_URL", "OLLAMA_BASE_URL");

    @Bean
    static BeanFactoryPostProcessor requiredSettings(Environment environment) {
        return beanFactory -> {
            List<String> missing = REQUIRED.stream()
                    .filter(name -> environment.getProperty(name, "").isBlank())
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Üretim profilinde zorunlu ortam değişkenleri eksik: " + missing);
            }
        };
    }
}
