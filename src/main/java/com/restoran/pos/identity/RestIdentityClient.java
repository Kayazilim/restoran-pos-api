package com.restoran.pos.identity;

import com.restoran.pos.exception.BadRequestException;
import com.restoran.pos.exception.ConflictException;
import com.restoran.pos.exception.ForbiddenOperationException;
import com.restoran.pos.exception.ResourceNotFoundException;
import com.restoran.pos.security.CurrentUserAuthentication;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

/**
 * {@link IdentityClient}'ın HTTP uygulaması. Bağlantı ve okuma süresi sınırlıdır; böylece yanıt vermeyen
 * kimlik servisi istekleri (ve tuttukları masa kilidini) süresiz bekletmez.
 */
@Component
public class RestIdentityClient implements IdentityClient {

    private static final Logger log = LoggerFactory.getLogger(RestIdentityClient.class);

    private final RestClient restClient;

    public RestIdentityClient(@Value("${pos.identity.base-url}") String baseUrl,
                              @Value("${pos.identity.connect-timeout-ms}") long connectTimeoutMs,
                              @Value("${pos.identity.read-timeout-ms}") long readTimeoutMs) {
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(connectTimeoutMs))
                .build());
        requestFactory.setReadTimeout(Duration.ofMillis(readTimeoutMs));
        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(requestFactory).build();
    }

    @Override
    public IdentityUser findUser(String sub) {
        return call(() -> required(restClient.get().uri("/api/users/by-sub/{sub}", sub)
                .header("Authorization", bearer())
                .retrieve().body(IdentityUser.class)), "Kullanıcı bulunamadı: sub=" + sub);
    }

    @Override
    public TableAccount createTableAccount(int tableNumber) {
        return call(() -> required(restClient.post().uri("/api/table-accounts")
                .header("Authorization", bearer())
                .body(Map.of("tableNumber", tableNumber))
                .retrieve().body(TableAccount.class)), "Masa hesabı bulunamadı.");
    }

    @Override
    public void renameTableAccount(String sub, int tableNumber) {
        call(() -> restClient.put().uri("/api/table-accounts/{sub}", sub)
                .header("Authorization", bearer())
                .body(Map.of("tableNumber", tableNumber))
                .retrieve().toBodilessEntity(), "Masa hesabı kimlik servisinde bulunamadı.");
    }

    @Override
    public TableAccount rotateTableSecret(String sub) {
        return call(() -> required(restClient.post().uri("/api/table-accounts/{sub}/secret", sub)
                .header("Authorization", bearer())
                .retrieve().body(TableAccount.class)), "Masa hesabı kimlik servisinde bulunamadı.");
    }

    @Override
    public void deleteTableAccount(String sub) {
        call(() -> restClient.delete().uri("/api/table-accounts/{sub}", sub)
                .header("Authorization", bearer())
                .retrieve().toBodilessEntity(), "Masa hesabı kimlik servisinde bulunamadı.");
    }

    private static <T> T call(Supplier<T> request, String notFoundMessage) {
        try {
            return request.get();
        } catch (RestClientResponseException ex) {
            switch (ex.getStatusCode().value()) {
                case 400 -> throw new BadRequestException("Kimlik servisi isteği geçersiz buldu.");
                case 401, 403 -> throw new ForbiddenOperationException(
                        "Kimlik servisi bu işlem için yetki vermedi.");
                case 404 -> throw new ResourceNotFoundException(notFoundMessage);
                case 409 -> throw new ConflictException(
                        "Kimlik servisinde çakışma: bu masa numarasına ait bir hesap zaten var.");
                default -> {
                    log.warn("Kimlik servisi hata döndü: durum {}", ex.getStatusCode().value());
                    throw new IdentityUnavailableException();
                }
            }
        } catch (RestClientException ex) {
            log.warn("Kimlik servisine ulaşılamadı: {}", ex.getClass().getSimpleName());
            throw new IdentityUnavailableException();
        }
    }

    private static <T> T required(T body) {
        if (body == null) {
            throw new IdentityUnavailableException();
        }
        return body;
    }

    private static String bearer() {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof CurrentUserAuthentication current) {
            return "Bearer " + current.getTokenValue();
        }
        throw new InsufficientAuthenticationException("Kimlik servisi çağrısı için oturum yok");
    }
}
