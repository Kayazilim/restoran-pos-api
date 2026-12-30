package com.restoran.pos;

import com.restoran.pos.security.JwtCurrentUserConverter;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistrar;

/** Güvenlik zinciri gerçektir; yalnız JWKS adresi yerel sunucuya, kimlik istemcisi sahtesine yönlendirilir. */
@TestConfiguration(proxyBeanMethods = false)
public class TestSecurityConfig {

    @Bean
    DynamicPropertyRegistrar jwtProperties() {
        return registry -> {
            registry.add("pos.jwt.jwks-uri", () -> TestJwt.JWKS_URI);
            registry.add("pos.jwt.issuer", () -> TestJwt.ISSUER);
            registry.add("pos.jwt.audience", () -> TestJwt.AUDIENCE);
            registry.add("pos.cors.allowed-origins", () -> "http://localhost:3000,http://localhost:5173");
            registry.add("pos.seed.demo-data", () -> "true");
        };
    }

    @Bean
    @Primary
    FakeIdentityClient fakeIdentityClient() {
        return new FakeIdentityClient();
    }

    @Bean
    TestAuth testAuth(JwtCurrentUserConverter converter) {
        return new TestAuth(converter);
    }
}
