package com.restoran.kimlik;

import com.restoran.kimlik.security.RsaKeyProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RsaKeyProviderTest {

    @TempDir
    Path directory;

    @Test
    void generatesOnceThenReloadsTheSameKey() {
        Path file = directory.resolve("keys/jwt-private.pem");
        String first = new RsaKeyProvider(file.toString()).signingKey().getKeyID();
        assertThat(file).content().startsWith("-----BEGIN PRIVATE KEY-----");
        assertThat(new RsaKeyProvider(file.toString()).signingKey().getKeyID()).isEqualTo(first);
    }

    @Test
    void corruptFileStopsStartupAndIsNotOverwritten() throws IOException {
        Path file = Files.writeString(directory.resolve("bozuk.pem"), "bozuk");
        assertThatThrownBy(() -> new RsaKeyProvider(file.toString()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JWT özel anahtarı okunamadı");
        assertThat(file).content().isEqualTo("bozuk");
    }
}
