package com.restoran.kimlik.service.impl;

import com.restoran.kimlik.entity.AccountType;
import com.restoran.kimlik.entity.Permission;
import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;
import com.restoran.kimlik.repository.PermissionRepository;
import com.restoran.kimlik.repository.RoleRepository;
import com.restoran.kimlik.repository.UserAccountRepository;
import com.restoran.kimlik.security.Permissions;
import com.restoran.kimlik.security.SystemRoles;
import com.restoran.kimlik.service.DataSeedService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Yetkiler ve sistem rolleri her açılışta koddaki tanımla eşitlenir. Demo hesapları yalnızca
 * {@code SEED_DEMO_DATA} açıkken ve hiç kullanıcı yokken yüklenir. {@code sub} değerleri sabittir;
 * ana API aynı değerleri bilir.
 */
@Service
public class DataSeedServiceImpl implements DataSeedService {

    private static final Logger log = LoggerFactory.getLogger(DataSeedServiceImpl.class);
    private static final String SUB_PREFIX = "00000000-0000-4000-8000-";

    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final UserAccountRepository userAccountRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean seedDemoData;

    public DataSeedServiceImpl(PermissionRepository permissionRepository,
                               RoleRepository roleRepository,
                               UserAccountRepository userAccountRepository,
                               PasswordEncoder passwordEncoder,
                               @Value("${kimlik.seed-demo-data}") boolean seedDemoData) {
        this.permissionRepository = permissionRepository;
        this.roleRepository = roleRepository;
        this.userAccountRepository = userAccountRepository;
        this.passwordEncoder = passwordEncoder;
        this.seedDemoData = seedDemoData;
    }

    @Override
    @Transactional
    public void seed() {
        Map<String, Role> roles = syncSystemRoles(syncPermissions());
        if (seedDemoData && userAccountRepository.count() == 0) {
            seedDemoUsers(roles);
            log.info("Örnek kullanıcılar ve masa hesapları yüklendi.");
        }
    }

    private Map<String, Permission> syncPermissions() {
        Map<String, Permission> permissions = new HashMap<>();
        Permissions.DESCRIPTIONS.forEach((name, description) -> permissions.put(name,
                permissionRepository.findByName(name)
                        .orElseGet(() -> permissionRepository.save(new Permission(name, description)))));
        return permissions;
    }

    private Map<String, Role> syncSystemRoles(Map<String, Permission> permissions) {
        Map<String, Role> roles = new HashMap<>();
        for (SystemRoles.Definition definition : SystemRoles.DEFINITIONS) {
            List<Permission> rolePermissions = definition.permissions().stream().map(permissions::get).toList();
            Role role = roleRepository.findByName(definition.name()).orElse(null);
            if (role == null) {
                role = new Role(definition.name(), definition.description(), true);
                role.replacePermissions(rolePermissions);
                roleRepository.save(role);
            } else {
                role.setDescription(definition.description());
                role.replacePermissions(rolePermissions);
                roleRepository.update(role);
            }
            roles.put(role.getName(), role);
        }
        return roles;
    }

    private void seedDemoUsers(Map<String, Role> roles) {
        createUser(1, "yonetici", "Yonetici123!", "Ayşe Yönetici", true, roles.get(SystemRoles.YONETICI));
        createUser(2, "garson1", "Garson123!", "Ahmet Garson", true, roles.get(SystemRoles.GARSON));
        createUser(3, "garson2", "Garson123!", "Elif Garson", true, roles.get(SystemRoles.GARSON));
        createUser(4, "kasiyer", "Kasiyer123!", "Mehmet Kasiyer", true, roles.get(SystemRoles.KASIYER));
        createUser(5, "mutfak", "Mutfak123!", "Fatma Mutfak", true, roles.get(SystemRoles.MUTFAK));
        createUser(6, "pasif.garson", "Garson123!", "Pasif Garson", false, roles.get(SystemRoles.GARSON));
        for (int number = 1; number <= 6; number++) {
            createUser(100 + number, "masa-" + number, "qr-masa-" + number, "Masa " + number + " müşterisi", true,
                    roles.get(SystemRoles.MUSTERI), AccountType.MASA);
        }
    }

    private void createUser(int subNumber, String username, String password, String fullName, boolean enabled,
                            Role role) {
        createUser(subNumber, username, password, fullName, enabled, role, AccountType.PERSONEL);
    }

    private void createUser(int subNumber, String username, String password, String fullName, boolean enabled,
                            Role role, AccountType type) {
        UserAccount user = new UserAccount(SUB_PREFIX + String.format("%012d", subNumber), username,
                passwordEncoder.encode(password), fullName, enabled, type);
        user.replaceRoles(List.of(role));
        userAccountRepository.save(user);
    }
}
