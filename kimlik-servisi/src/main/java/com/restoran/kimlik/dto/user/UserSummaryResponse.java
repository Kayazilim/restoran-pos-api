package com.restoran.kimlik.dto.user;

import com.restoran.kimlik.entity.Role;
import com.restoran.kimlik.entity.UserAccount;

import java.util.List;

public record UserSummaryResponse(String sub, String username, String fullName, boolean enabled, List<String> roles) {

    public static UserSummaryResponse from(UserAccount user) {
        return new UserSummaryResponse(user.getPublicId(), user.getUsername(), user.getFullName(), user.isEnabled(),
                user.getRoles().stream().map(Role::getName).sorted().toList());
    }
}
