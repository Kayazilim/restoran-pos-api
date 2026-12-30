package com.restoran.kimlik.service.impl;

import com.restoran.kimlik.dto.user.PasswordChangeRequest;
import com.restoran.kimlik.dto.user.UserCreateRequest;
import com.restoran.kimlik.dto.user.UserPatchRequest;
import com.restoran.kimlik.dto.user.UserResponse;
import com.restoran.kimlik.dto.user.UserSummaryResponse;
import com.restoran.kimlik.dto.user.UserUpdateRequest;
import com.restoran.kimlik.entity.AccountType;
import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;
import com.restoran.kimlik.exception.BadRequestException;
import com.restoran.kimlik.exception.ConflictException;
import com.restoran.kimlik.exception.ResourceNotFoundException;
import com.restoran.kimlik.repository.RoleRepository;
import com.restoran.kimlik.repository.UserAccountRepository;
import com.restoran.kimlik.security.SystemRoles;
import com.restoran.kimlik.security.Permissions;
import com.restoran.kimlik.service.UserService;
import com.restoran.kimlik.util.PatchGuard;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Personel hesapları ve rol atamaları (yalnızca yönetici). Masa (QR) hesapları /api/table-accounts üzerinden
 * (ana API'nin /api/tables uçları aracılığıyla) yönetilir.
 *
 * <p>Token'lar durumsuzdur: pasifleştirme, rol veya parola değişikliği ve silme, daha önce verilmiş token'ları
 * süreleri dolana (varsayılan 15 dk) kadar etkilemez; yalnızca yeni girişleri etkiler.</p>
 */
@Service
public class UserServiceImpl implements UserService {

    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(UserAccountRepository userAccountRepository,
                           RoleRepository roleRepository,
                           PasswordEncoder passwordEncoder) {
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public List<UserResponse> findAll(String role, Boolean enabled) {
        return userAccountRepository.search(role, enabled).stream().map(UserResponse::from).toList();
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public UserResponse findById(Long id) {
        return UserResponse.from(getUser(id));
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_READ + "')")
    @Override
    @Transactional(readOnly = true)
    public UserSummaryResponse findBySub(String sub) {
        return userAccountRepository.findByPublicId(sub).map(UserSummaryResponse::from)
                .orElseThrow(() -> new ResourceNotFoundException("Kullanıcı bulunamadı: sub=" + sub));
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Override
    @Transactional
    public UserResponse create(UserCreateRequest request) {
        String username = request.username().trim();
        ensureUsernameIsUnique(username, null);
        UserAccount user = new UserAccount(username, passwordEncoder.encode(request.password()),
                request.fullName().trim(), request.enabled() == null || request.enabled(), AccountType.PERSONEL);
        user.replaceRoles(resolveRoles(request.roles()));
        return UserResponse.from(userAccountRepository.save(user));
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Override
    @Transactional
    public UserResponse update(Long id, UserUpdateRequest request, String actorSub) {
        UserAccount user = getUser(id);
        if (user.isTableAccount()) {
            throw new ConflictException("Masa (QR) hesapları ana API'nin /api/tables uç noktalarından yönetilir; "
                    + "burada yalnızca PATCH ile aktiflik değiştirilebilir.");
        }
        List<Role> roles = resolveRoles(request.roles());
        guardSelfModification(actorSub, user, request.enabled(), roles);

        String username = request.username().trim();
        ensureUsernameIsUnique(username, id);
        user.setUsername(username);
        user.setFullName(request.fullName().trim());
        user.setEnabled(request.enabled());
        user.replaceRoles(roles);
        return UserResponse.from(userAccountRepository.update(user));
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Override
    @Transactional
    public UserResponse patch(Long id, UserPatchRequest request, String actorSub) {
        PatchGuard.ensureIdUnchanged(id, request.id());
        UserAccount user = getUser(id);
        if (user.isTableAccount()
                && (request.username() != null || request.fullName() != null || request.roles() != null)) {
            throw new ConflictException("Masa (QR) hesaplarında yalnızca 'enabled' alanı değiştirilebilir.");
        }
        List<Role> roles = request.roles() != null ? resolveRoles(request.roles()) : null;
        guardSelfModification(actorSub, user, request.enabled(), roles);

        if (request.username() != null) {
            String username = request.username().trim();
            ensureUsernameIsUnique(username, id);
            user.setUsername(username);
        }
        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.enabled() != null) {
            user.setEnabled(request.enabled());
        }
        if (roles != null) {
            user.replaceRoles(roles);
        }
        return UserResponse.from(userAccountRepository.update(user));
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_WRITE + "')")
    @Override
    @Transactional
    public void changePassword(Long id, PasswordChangeRequest request) {
        UserAccount user = getUser(id);
        if (user.isTableAccount()) {
            throw new ConflictException("Masa hesaplarının anahtarı POST /api/table-accounts/{sub}/secret ile yenilenir.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        userAccountRepository.update(user);
    }

    @PreAuthorize("hasAuthority('" + Permissions.USER_DELETE + "')")
    @Override
    @Transactional
    public void delete(Long id, String actorSub) {
        UserAccount user = getUser(id);
        if (user.getPublicId().equals(actorSub)) {
            throw new ConflictException("Kendi hesabınızı silemezsiniz.");
        }
        if (user.isTableAccount()) {
            throw new ConflictException("Masa (QR) hesapları, masa silindiğinde otomatik silinir.");
        }
        // Sipariş/ödeme geçmişi ana API'dedir ve orada sub + ad kopyası olarak saklanır; bu yüzden burada
        // geçmiş denetimi yapılmaz. Geçici ayrılıklar için hesabı pasifleştirmek (enabled=false) tercih edilmelidir.
        userAccountRepository.delete(user);
    }

    private List<Role> resolveRoles(Set<String> roleNames) {
        Set<String> normalized = roleNames.stream()
                .map(name -> name.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
        if (normalized.contains(SystemRoles.MUSTERI)) {
            throw new BadRequestException("MUSTERI rolü yalnızca masa hesaplarına atanır; masa oluşturulurken otomatik verilir.");
        }
        List<Role> roles = roleRepository.findByNames(normalized);
        if (roles.size() != normalized.size()) {
            Set<String> found = roles.stream().map(Role::getName).collect(Collectors.toSet());
            List<String> unknown = normalized.stream().filter(name -> !found.contains(name)).sorted().toList();
            throw new BadRequestException("Tanımsız rol: " + unknown);
        }
        return roles;
    }

    /** Yöneticinin kendi hesabını pasifleştirerek veya yönetici rolünü kaldırarak sistemi kilitlemesini engeller. */
    private static void guardSelfModification(String actorSub, UserAccount user, Boolean enabled, List<Role> roles) {
        if (!user.getPublicId().equals(actorSub)) {
            return;
        }
        if (Boolean.FALSE.equals(enabled)) {
            throw new ConflictException("Kendi hesabınızı pasifleştiremezsiniz.");
        }
        if (roles != null && roles.stream().noneMatch(role -> role.getName().equals(SystemRoles.YONETICI))) {
            throw new ConflictException("Kendi hesabınızdan YONETICI rolünü kaldıramazsınız.");
        }
    }

    private void ensureUsernameIsUnique(String username, Long excludeId) {
        if (userAccountRepository.existsByUsername(username, excludeId)) {
            throw new ConflictException("Bu kullanıcı adı zaten kullanımda: " + username);
        }
    }

    private UserAccount getUser(Long id) {
        return userAccountRepository.findById(id).orElseThrow(() -> ResourceNotFoundException.of("Kullanıcı", id));
    }
}
