package com.restoran.pos.identity;

import java.util.Set;

public record IdentityUser(String sub, String username, String fullName, boolean enabled, Set<String> roles) {
}
