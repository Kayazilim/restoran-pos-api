package com.restoran.kimlik.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;

/**
 * Token imzalama anahtarı. PKCS#8 PEM dosyası yoksa ilk açılışta RSA-2048 üretilip yazılır, varsa yüklenir.
 * Bozuk dosyanın üzerine yazılmaz: uygulama açıklayıcı bir hatayla durur.
 */
@Component
public class RsaKeyProvider {

    private static final Logger log = LoggerFactory.getLogger(RsaKeyProvider.class);
    private static final String PEM_HEADER = "-----BEGIN PRIVATE KEY-----";
    private static final String PEM_FOOTER = "-----END PRIVATE KEY-----";
    private static final int KEY_SIZE = 2048;

    private final RSAKey rsaKey;
    private final RSAPublicKey publicKey;

    public RsaKeyProvider(@Value("${kimlik.jwt.private-key-path}") String privateKeyPath) {
        Path path = Path.of(privateKeyPath).toAbsolutePath();
        if (Files.notExists(path)) {
            generate(path);
        }
        RSAPrivateCrtKey privateKey = load(path);
        try {
            this.publicKey = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(privateKey.getModulus(), privateKey.getPublicExponent()));
            this.rsaKey = new RSAKey.Builder(publicKey)
                    .privateKey((PrivateKey) privateKey)
                    .keyUse(KeyUse.SIGNATURE)
                    .algorithm(JWSAlgorithm.RS256)
                    .keyIDFromThumbprint()
                    .build();
        } catch (GeneralSecurityException | JOSEException ex) {
            throw new IllegalStateException("JWT anahtarı hazırlanamadı: " + path, ex);
        }
        log.info("JWT imzalama anahtarı yüklendi (kid={}).", rsaKey.getKeyID());
    }

    /** Özel anahtarı da içerir; yalnızca imzalama için kullanılır, dışarı verilmez. */
    public RSAKey signingKey() {
        return rsaKey;
    }

    public RSAPublicKey publicKey() {
        return publicKey;
    }

    private static void generate(Path path) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(KEY_SIZE);
            byte[] encoded = generator.generateKeyPair().getPrivate().getEncoded();
            String pem = PEM_HEADER + "\n"
                    + Base64.getMimeEncoder(64, new byte[]{'\n'}).encodeToString(encoded)
                    + "\n" + PEM_FOOTER + "\n";

            Files.createDirectories(path.getParent());
            // Yarım yazılmış anahtar kalmaması için önce geçici dosyaya yazılıp taşınır.
            Path temp = Files.createTempFile(path.getParent(), "jwt-", ".tmp");
            if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
                Files.setPosixFilePermissions(temp, PosixFilePermissions.fromString("rw-------"));
            }
            Files.writeString(temp, pem, StandardCharsets.US_ASCII);
            Files.move(temp, path, StandardCopyOption.ATOMIC_MOVE);
            log.info("Yeni RSA-{} özel anahtarı üretildi: {}", KEY_SIZE, path);
        } catch (IOException | GeneralSecurityException ex) {
            throw new IllegalStateException("JWT özel anahtarı üretilemedi: " + path
                    + " (dizin yazılabilir mi?)", ex);
        }
    }

    private static RSAPrivateCrtKey load(Path path) {
        String problem = "JWT özel anahtarı okunamadı: " + path
                + ". Dosya PKCS#8 PEM biçiminde, en az " + KEY_SIZE + " bit bir RSA özel anahtarı olmalıdır.";
        try {
            String pem = Files.readString(path, StandardCharsets.US_ASCII).strip();
            if (!pem.startsWith(PEM_HEADER) || !pem.endsWith(PEM_FOOTER)) {
                throw new IllegalStateException(problem);
            }
            byte[] der = Base64.getMimeDecoder()
                    .decode(pem.substring(PEM_HEADER.length(), pem.length() - PEM_FOOTER.length()));
            PrivateKey key = KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            if (!(key instanceof RSAPrivateCrtKey rsa) || rsa.getModulus().bitLength() < KEY_SIZE) {
                throw new IllegalStateException(problem);
            }
            return rsa;
        } catch (IOException | GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException(problem, ex);
        }
    }
}
