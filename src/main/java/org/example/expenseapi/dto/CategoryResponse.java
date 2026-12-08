package org.example.expenseapi.dto;

import org.example.expenseapi.model.Category;

public record CategoryResponse(Long id, String name, Long userId, boolean isGlobal) {
    public static CategoryResponse from(Category c) {
        Long ownerId = c.getUser() != null ? c.getUser().getId() : null;
        return new CategoryResponse(c.getId(), c.getName(), ownerId, ownerId == null);
    }
}