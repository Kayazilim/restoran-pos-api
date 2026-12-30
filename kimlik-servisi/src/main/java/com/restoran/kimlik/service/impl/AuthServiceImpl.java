package com.restoran.kimlik.service.impl;

import com.restoran.kimlik.dto.auth.LoginRequest;
import com.restoran.kimlik.dto.auth.LoginResponse;
import com.restoran.kimlik.entity.UserAccount;
import com.restoran.kimlik.repository.UserAccountRepository;
import com.restoran.kimlik.security.TokenIssuer;
import com.restoran.kimlik.service.AuthService;
import com.restoran.kimlik.util.LogSanitizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
public class AuthServiceImpl implements AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthServiceImpl.class);

    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenIssuer tokenIssuer;
    /** Bilinmeyen kullanıcıda da aynı maliyette Argon2id doğrulaması yapılır (zamanlama sızıntısı olmasın). */
    private final String dummyHash;

    public AuthServiceImpl(UserAccountRepository userAccountRepository, PasswordEncoder passwordEncoder,
                           TokenIssuer tokenIssuer) {
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenIssuer = tokenIssuer;
        this.dummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    @Override
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        Optional<UserAccount> found = userAccountRepository.findByUsername(request.username().trim());
        boolean passwordMatches = passwordEncoder.matches(request.password(),
                found.map(UserAccount::getPasswordHash).orElse(dummyHash));
        if (found.isEmpty() || !passwordMatches || !found.get().isEnabled()) {
            log.warn("Başarısız giriş denemesi: kullanıcı='{}'", LogSanitizer.clean(request.username()));
            throw new BadCredentialsException("Kullanıcı adı veya parola hatalı.");
        }
        TokenIssuer.IssuedToken token = tokenIssuer.issue(found.get());
        return new LoginResponse(token.value(), "Bearer", token.expiresInSeconds(), token.roles(), token.scope());
    }
}
