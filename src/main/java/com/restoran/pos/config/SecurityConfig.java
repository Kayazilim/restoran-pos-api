package com.restoran.pos.config;

import com.restoran.pos.security.JwtCurrentUserConverter;
import com.restoran.pos.security.RestAccessDeniedHandler;
import com.restoran.pos.security.RestAuthenticationEntryPoint;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.ObjectPostProcessor;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimNames;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.JwtTypeValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import static com.restoran.pos.security.Permissions.ACTUATOR_READ;
import static com.restoran.pos.security.Permissions.ASSISTANT_USE;
import static com.restoran.pos.security.Permissions.BILL_READ;
import static com.restoran.pos.security.Permissions.BILL_WRITE;
import static com.restoran.pos.security.Permissions.KITCHEN_READ;
import static com.restoran.pos.security.Permissions.KITCHEN_WRITE;
import static com.restoran.pos.security.Permissions.KNOWLEDGE_DELETE;
import static com.restoran.pos.security.Permissions.KNOWLEDGE_READ;
import static com.restoran.pos.security.Permissions.KNOWLEDGE_WRITE;
import static com.restoran.pos.security.Permissions.MENU_READ;
import static com.restoran.pos.security.Permissions.ORDER_DELETE;
import static com.restoran.pos.security.Permissions.ORDER_READ;
import static com.restoran.pos.security.Permissions.ORDER_WRITE;
import static com.restoran.pos.security.Permissions.PRODUCT_DELETE;
import static com.restoran.pos.security.Permissions.PRODUCT_READ;
import static com.restoran.pos.security.Permissions.PRODUCT_WRITE;
import static com.restoran.pos.security.Permissions.REPORT_READ;
import static com.restoran.pos.security.Permissions.REVIEW_ANALYZE;
import static com.restoran.pos.security.Permissions.REVIEW_DELETE;
import static com.restoran.pos.security.Permissions.REVIEW_READ;
import static com.restoran.pos.security.Permissions.REVIEW_WRITE;
import static com.restoran.pos.security.Permissions.TABLE_DELETE;
import static com.restoran.pos.security.Permissions.TABLE_READ;
import static com.restoran.pos.security.Permissions.TABLE_WRITE;

/**
 * JWT Resource Server ve HTTP metodu + uç nokta yolu üzerinden yetkilendirme.
 * Okuma (READ), ekleme/güncelleme (WRITE; PUT ve PATCH dahil) ve silme (DELETE) ayrı yetki düzeyleridir.
 * Ek olarak @PreAuthorize (controller ve servis) ile kayıt sahipliği servis katmanında korunur.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Kimlik doğrulaması gerektirmeyen uç noktalar: API dokümantasyonu ile temel sağlık/bilgi uç noktaları. */
    private static final String[] PUBLIC_ENDPOINTS = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**",
            "/actuator/health", "/actuator/health/**", "/actuator/info", "/error"
    };

    private static final Duration JWKS_TIMEOUT = Duration.ofSeconds(3);

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   JwtCurrentUserConverter jwtConverter) throws Exception {
        http
                // Durumsuz (stateless) REST API. CSRF koruması kapalıdır, çünkü çerez veya oturum yoktur:
                // kimlik yalnızca istemcinin bilerek eklediği "Authorization: Bearer" başlığıyla taşınır.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .cors(Customizer.withDefaults())
                .oauth2ResourceServer(oauth2 -> oauth2
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtConverter))
                        // Varsayılan işleyici JWKS'e ulaşılamadığında hatayı fırlatır (500); burada 503'e çevrilir.
                        .withObjectPostProcessor(new ObjectPostProcessor<BearerTokenAuthenticationFilter>() {
                            @Override
                            public <O extends BearerTokenAuthenticationFilter> O postProcess(O filter) {
                                filter.setAuthenticationFailureHandler(authenticationEntryPoint::commence);
                                return filter;
                            }
                        }))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        // SSE akışının asenkron devamı ve hata yönlendirmeleri, ilk istekte zaten yetkilendirilmiştir.
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        // Yönetim bilgisi sunan diğer Actuator uç noktaları (ör. metrics) yalnızca yöneticiye açık
                        .requestMatchers("/actuator/**").hasAuthority(ACTUATOR_READ)

                        // Menü: tüm roller görür
                        .requestMatchers(HttpMethod.GET, "/api/menu/**").hasAuthority(MENU_READ)

                        // Ürün, fiyat ve stok: yalnızca yönetici
                        .requestMatchers(HttpMethod.GET, "/api/products/**").hasAuthority(PRODUCT_READ)
                        .requestMatchers(HttpMethod.POST, "/api/products/**").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/products/**").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/products/**").hasAuthority(PRODUCT_WRITE)
                        // Üründen alerjen çıkarmak ürün güncellemesidir (genel silme kuralından önce gelmeli)
                        .requestMatchers(HttpMethod.DELETE, "/api/products/*/allergens/*").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/products/**").hasAuthority(PRODUCT_DELETE)

                        // Alerjen tanımları
                        .requestMatchers(HttpMethod.GET, "/api/allergens/**").hasAuthority(MENU_READ)
                        .requestMatchers(HttpMethod.POST, "/api/allergens/**").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/allergens/**").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/allergens/**").hasAuthority(PRODUCT_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/allergens/**").hasAuthority(PRODUCT_DELETE)

                        // Masalar
                        .requestMatchers(HttpMethod.GET, "/api/tables/**").hasAuthority(TABLE_READ)
                        .requestMatchers(HttpMethod.POST, "/api/tables/**").hasAuthority(TABLE_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/tables/**").hasAuthority(TABLE_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/tables/**").hasAuthority(TABLE_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/tables/**").hasAuthority(TABLE_DELETE)

                        // Sipariş yorumları (genel sipariş kurallarından ÖNCE gelmeli)
                        .requestMatchers(HttpMethod.GET, "/api/orders/*/review", "/api/reviews/**")
                        .hasAuthority(REVIEW_READ)
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/review").hasAuthority(REVIEW_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/orders/*/review").hasAuthority(REVIEW_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/orders/*/review").hasAuthority(REVIEW_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/orders/*/review").hasAuthority(REVIEW_DELETE)
                        .requestMatchers(HttpMethod.POST, "/api/reviews/*/analysis").hasAuthority(REVIEW_ANALYZE)

                        // Siparişler
                        .requestMatchers(HttpMethod.GET, "/api/orders/**").hasAuthority(ORDER_READ)
                        .requestMatchers(HttpMethod.POST, "/api/orders/**").hasAuthority(ORDER_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/orders/**").hasAuthority(ORDER_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/orders/**").hasAuthority(ORDER_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/orders/**").hasAuthority(ORDER_DELETE)

                        // Mutfak: fiyat ve stok içermeyen sipariş görünümü, durum güncelleme ve SSE akışı
                        .requestMatchers(HttpMethod.GET, "/api/kitchen/**").hasAuthority(KITCHEN_READ)
                        .requestMatchers(HttpMethod.PATCH, "/api/kitchen/**").hasAuthority(KITCHEN_WRITE)

                        // Adisyon ve ödeme
                        .requestMatchers(HttpMethod.GET, "/api/bills/**").hasAuthority(BILL_READ)
                        .requestMatchers(HttpMethod.POST, "/api/bills/**").hasAuthority(BILL_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/bills/**").hasAuthority(BILL_WRITE)

                        // Raporlar
                        .requestMatchers(HttpMethod.GET, "/api/reports/**").hasAuthority(REPORT_READ)

                        // Asistan ve asistanın referans belgeleri
                        .requestMatchers(HttpMethod.POST, "/api/assistant/questions", "/api/assistant/search")
                        .hasAuthority(ASSISTANT_USE)
                        .requestMatchers(HttpMethod.POST, "/api/assistant/index").hasAuthority(KNOWLEDGE_WRITE)
                        .requestMatchers(HttpMethod.GET, "/api/knowledge-documents/**").hasAuthority(KNOWLEDGE_READ)
                        .requestMatchers(HttpMethod.POST, "/api/knowledge-documents/**").hasAuthority(KNOWLEDGE_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/knowledge-documents/**").hasAuthority(KNOWLEDGE_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/knowledge-documents/**").hasAuthority(KNOWLEDGE_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/knowledge-documents/**").hasAuthority(KNOWLEDGE_DELETE)

                        .anyRequest().authenticated());
        return http.build();
    }

    /**
     * İmza yalnız RS256 ve kimlik servisinin JWKS'i ile; ayrıca typ=at+jwt, iss, aud, exp ve nbf doğrulanır.
     * JWKS ilk token geldiğinde indirilir: kimlik servisi kapalıyken de uygulama açılır.
     */
    @Bean
    public JwtDecoder jwtDecoder(@Value("${pos.jwt.jwks-uri}") String jwksUri,
                                 @Value("${pos.jwt.issuer}") String issuer,
                                 @Value("${pos.jwt.audience}") String audience) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(JWKS_TIMEOUT);
        requestFactory.setReadTimeout(JWKS_TIMEOUT);
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(jwksUri)
                .jwsAlgorithm(SignatureAlgorithm.RS256)
                .restOperations(new RestTemplate(requestFactory))
                // Nimbus'un varsayılan typ denetimi yerine aşağıdaki zorunlu at+jwt denetimi kullanılır.
                .validateType(false)
                .build();
        JwtTypeValidator typeValidator = new JwtTypeValidator("at+jwt");
        typeValidator.setAllowEmpty(false);
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                typeValidator,
                new JwtTimestampValidator(),
                new JwtClaimValidator<Instant>(JwtClaimNames.EXP, Objects::nonNull),
                new JwtClaimValidator<Object>(JwtClaimNames.ISS,
                        value -> value != null && issuer.equals(value.toString())),
                new JwtClaimValidator<List<String>>(JwtClaimNames.AUD,
                        value -> value != null && value.contains(audience))));
        return decoder;
    }

    /** Tarayıcı istemcileri: yalnız izinli kökenler; çerez kullanılmadığı için allowCredentials=false. */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${pos.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id"));
        configuration.setExposedHeaders(List.of("X-Request-Id", "Location"));
        configuration.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
