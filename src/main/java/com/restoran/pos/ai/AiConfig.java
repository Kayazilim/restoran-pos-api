package com.restoran.pos.ai;

import org.springframework.ai.ollama.api.OllamaApi;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

/**
 * Ollama istemcisi: sohbet ve embedding çağrıları aynı bağlantı ve okuma zaman aşımını kullanır. Süre dolunca
 * HTTP isteği iptal edilir. İstemci oluşturmak bağlantı açmaz; uygulama Ollama olmadan da açılır.
 */
@Configuration
public class AiConfig {

    @Bean
    OllamaApi ollamaApi(@Value("${spring.ai.ollama.base-url}") String baseUrl,
                        @Value("${pos.ai.connect-timeout}") Duration connectTimeout,
                        @Value("${pos.ai.read-timeout}") Duration readTimeout) {
        return ollamaApi(baseUrl, RestClient.builder(), connectTimeout, readTimeout);
    }

    static OllamaApi ollamaApi(String baseUrl, RestClient.Builder builder, Duration connectTimeout,
                               Duration readTimeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return OllamaApi.builder()
                .baseUrl(baseUrl)
                .restClientBuilder(builder.requestFactory(requestFactory))
                .build();
    }
}
