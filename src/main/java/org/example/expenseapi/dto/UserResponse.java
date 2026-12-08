package org.example.expenseapi.dto;

import org.example.expenseapi.model.User;

public record UserResponse(
        Long id,
        String username,
        String name,
        String role,
        Long defaultCurrencyId,
        String defaultCurrencyCode
) {
    public static UserResponse from(User u) {
        Long currencyId = u.getDefaultCurrency() != null ? u.getDefaultCurrency().getId() : null;
        String currencyCode = u.getDefaultCurrency() != null ? u.getDefaultCurrency().getCode() : null;
        return new UserResponse(u.getId(), u.getUsername(), u.getName(), u.getRole(), currencyId, currencyCode);
    }
}