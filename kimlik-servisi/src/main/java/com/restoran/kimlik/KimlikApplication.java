package com.restoran.kimlik;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

/** Kimlik servisi: hesapları yönetir ve RS256 imzalı erişim token'ı üretir. */
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class KimlikApplication {

    public static void main(String[] args) {
        SpringApplication.run(KimlikApplication.class, args);
    }
}
