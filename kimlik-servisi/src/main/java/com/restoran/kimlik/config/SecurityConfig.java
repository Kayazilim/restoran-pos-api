package com.restoran.kimlik.config;

import com.restoran.kimlik.security.JwtAuthorities;
import com.restoran.kimlik.security.RestAccessDeniedHandler;
import com.restoran.kimlik.security.RestAuthenticationEntryPoint;
import com.restoran.kimlik.security.RsaKeyProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Set;

import static com.restoran.kimlik.security.Permissions.ACTUATOR_READ;
import static com.restoran.kimlik.security.Permissions.ROLES_DELETE;
import static com.restoran.kimlik.security.Permissions.ROLES_READ;
import static com.restoran.kimlik.security.Permissions.ROLES_WRITE;
import static com.restoran.kimlik.security.Permissions.USER_DELETE;
import static com.restoran.kimlik.security.Permissions.USER_READ;
import static com.restoran.kimlik.security.Permissions.USER_WRITE;

/**
 * Bearer token (JWT) ile kimlik doğrulama; yetkilendirme hem URL kurallarıyla hem de servis katmanındaki
 * {@code @PreAuthorize} ile yapılır. Servis kendi ürettiği token'ı kendi açık anahtarıyla yerel olarak doğrular.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Set<String> ANONYMOUS_AUTH_ENDPOINTS = Set.of("/auth/login", "/auth/jwks");

    private static final String[] PUBLIC_ENDPOINTS = {
            "/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs", "/v3/api-docs/**",
            "/actuator/health", "/actuator/health/**", "/actuator/info", "/error"
    };

    // Argon2id parametreleri: 16 bayt salt, 32 bayt hash, 1 iş parçacığı, 16 MB bellek, 2 iterasyon.
    private static final int ARGON2_SALT_LENGTH = 16;
    private static final int ARGON2_HASH_LENGTH = 32;
    private static final int ARGON2_PARALLELISM = 1;
    private static final int ARGON2_MEMORY_KB = 1 << 14;
    private static final int ARGON2_ITERATIONS = 2;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   RsaKeyProvider keyProvider,
                                                   RestAuthenticationEntryPoint authenticationEntryPoint,
                                                   RestAccessDeniedHandler accessDeniedHandler,
                                                   @Value("${kimlik.jwt.issuer}") String issuer,
                                                   @Value("${kimlik.jwt.audience}") String audience) throws Exception {
        http
                // CSRF kapalı: oturum ve çerez yok; kimlik yalnızca Authorization başlığındaki token'dan okunur ve
                // tarayıcı bu başlığı başka siteden gelen isteklere kendiliğinden eklemez.
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {
                })
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .oauth2ResourceServer(resourceServer -> resourceServer
                        .bearerTokenResolver(bearerTokenResolver())
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler)
                        .jwt(jwt -> jwt
                                .decoder(JwtAuthorities.decoder(keyProvider.publicKey(), issuer, audience))
                                .jwtAuthenticationConverter(JwtAuthorities.converter())))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/auth/login").permitAll()
                        .requestMatchers(HttpMethod.GET, "/auth/jwks").permitAll()
                        .requestMatchers(PUBLIC_ENDPOINTS).permitAll()
                        .requestMatchers("/actuator/**").hasAuthority(ACTUATOR_READ)

                        .requestMatchers(HttpMethod.GET, "/api/users/**").hasAuthority(USER_READ)
                        .requestMatchers(HttpMethod.POST, "/api/users/**", "/api/table-accounts/**").hasAuthority(USER_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/users/**", "/api/table-accounts/**").hasAuthority(USER_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/users/**").hasAuthority(USER_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/users/**", "/api/table-accounts/**").hasAuthority(USER_DELETE)

                        .requestMatchers(HttpMethod.GET, "/api/roles/**", "/api/permissions/**").hasAuthority(ROLES_READ)
                        .requestMatchers(HttpMethod.POST, "/api/roles/**").hasAuthority(ROLES_WRITE)
                        .requestMatchers(HttpMethod.PUT, "/api/roles/**").hasAuthority(ROLES_WRITE)
                        .requestMatchers(HttpMethod.PATCH, "/api/roles/**").hasAuthority(ROLES_WRITE)
                        .requestMatchers(HttpMethod.DELETE, "/api/roles/**").hasAuthority(ROLES_DELETE)

                        .anyRequest().authenticated());
        return http.build();
    }

    /** Giriş ve JWKS uçlarında istemcide kalmış eski bir token yüzünden 401 dönülmez. */
    private static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return request -> ANONYMOUS_AUTH_ENDPOINTS.contains(
                request.getRequestURI().substring(request.getContextPath().length()))
                ? null : delegate.resolve(request);
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${kimlik.cors.allowed-origins}") List<String> allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(allowedOrigins.stream().map(String::trim).filter(o -> !o.isEmpty()).toList());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Idempotency-Key", "X-Request-Id"));
        configuration.setExposedHeaders(List.of("X-Request-Id", "Location"));
        configuration.setAllowCredentials(false);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    /** Parolalar Argon2id ile hash'lenir ve users.password_hash sütununda tam biçimiyle saklanır. */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(ARGON2_SALT_LENGTH, ARGON2_HASH_LENGTH, ARGON2_PARALLELISM,
                ARGON2_MEMORY_KB, ARGON2_ITERATIONS);
    }
}
