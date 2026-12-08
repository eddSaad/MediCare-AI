package com.medicare.backend.dto.auth;

import com.medicare.backend.entity.User;
import com.medicare.backend.entity.enums.Role;

import java.time.Instant;

public record UserResponse(Long id, String email, Role role, boolean enabled, Instant createdAt) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getEmail(), user.getRole(), user.isEnabled(), user.getCreatedAt());
    }
}
