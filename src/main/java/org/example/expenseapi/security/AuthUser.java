package org.example.expenseapi.security;

public record AuthUser(Long id, String username, String role) {
    public boolean isAdmin() {
        return "admin".equalsIgnoreCase(role);
    }

    public boolean isAuditor() {
        return "auditor".equalsIgnoreCase(role);
    }

    public boolean isUser() {
        return "user".equalsIgnoreCase(role);
    }
}