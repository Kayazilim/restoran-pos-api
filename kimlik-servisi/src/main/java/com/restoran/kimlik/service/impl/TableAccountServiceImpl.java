package com.restoran.kimlik.service.impl;

import com.restoran.kimlik.dto.table.TableAccountResponse;
import com.restoran.kimlik.dto.table.TableAccountSecretResponse;
import com.restoran.kimlik.entity.AccountType;
import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;
import com.restoran.kimlik.exception.ConflictException;
import com.restoran.kimlik.exception.ResourceNotFoundException;
import com.restoran.kimlik.repository.RoleRepository;
import com.restoran.kimlik.repository.UserAccountRepository;
import com.restoran.kimlik.security.Permissions;
import com.restoran.kimlik.security.SystemRoles;
import com.restoran.kimlik.service.TableAccountService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.List;

@Service
public class TableAccountServiceImpl implements TableAccountService {

    private static final String USERNAME_PREFIX = "masa-";
    private static final int SECRET_BYTES = 18;

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final SecureRandom secureRandom;

    public TableAccountServiceImpl(UserAccountRepository userAccountRepository, RoleRepository roleRepository,
                                   PasswordEncoder passwordEncoder, SecureRandom secureRandom) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.secureRandom = secureRandom;
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Transactional
    public TableAccountSecretResponse create(int tableNumber) {
        String username = username(tableNumber);
        ensureUsernameIsFree(username, null);
        Role customerRole = roleRepository.findByName(SystemRoles.MUSTERI)
                .orElseThrow(() -> new IllegalStateException("MUSTERI rolü veritabanında tanımlı değil"));
        String secret = newSecret();
        UserAccount account = new UserAccount(username, passwordEncoder.encode(secret), fullName(tableNumber), true,
                AccountType.MASA);
        account.replaceRoles(List.of(customerRole));
        userAccountRepository.save(account);
        return new TableAccountSecretResponse(account.getPublicId(), username, secret);
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Transactional
    public TableAccountResponse rename(String sub, int tableNumber) {
        UserAccount account = getTableAccount(sub);
        String username = username(tableNumber);
        ensureUsernameIsFree(username, account.getId());
        account.setUsername(username);
        account.setFullName(fullName(tableNumber));
        userAccountRepository.update(account);
        return new TableAccountResponse(sub, username);
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Transactional
    public TableAccountSecretResponse renewSecret(String sub) {
        UserAccount account = getTableAccount(sub);
        String secret = newSecret();
        // Eski QR anahtarıyla bu andan itibaren giriş yapılamaz.
        account.setPasswordHash(passwordEncoder.encode(secret));
        userAccountRepository.update(account);
        return new TableAccountSecretResponse(sub, account.getUsername(), secret);
    }

    @Override
    @PreAuthorize("hasAuthority('" + Permissions.USER_DELETE + "')")
    @Transactional
    public void delete(String sub) {
        userAccountRepository.delete(getTableAccount(sub));
    }

    /** Personel hesapları bu uçlardan yönetilemez: masa hesabı olmayan sub "bulunamadı" sayılır. */
    private UserAccount getTableAccount(String sub) {
        return userAccountRepository.findByPublicId(sub)
                .filter(UserAccount::isTableAccount)
                .orElseThrow(() -> new ResourceNotFoundException("Masa hesabı bulunamadı: sub=" + sub));
    }

    private void ensureUsernameIsFree(String username, Long excludeId) {
        if (userAccountRepository.existsByUsername(username, excludeId)) {
            throw new ConflictException("'" + username + "' kullanıcı adı zaten kullanımda.");
        }
    }

    private String newSecret() {
        byte[] bytes = new byte[SECRET_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String username(int tableNumber) {
        return USERNAME_PREFIX + tableNumber;
    }

    private static String fullName(int tableNumber) {
        return "Masa " + tableNumber + " müşterisi";
    }
}
