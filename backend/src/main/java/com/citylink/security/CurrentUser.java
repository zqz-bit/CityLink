package com.citylink.security;

public record CurrentUser(long id, String role) {
    public boolean admin() {
        return "ADMIN".equals(role);
    }
}
