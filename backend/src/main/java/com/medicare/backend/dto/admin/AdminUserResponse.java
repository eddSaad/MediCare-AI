package com.medicare.backend.dto.admin;

import com.medicare.backend.entity.User;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.Role;

import java.time.Instant;

public record AdminUserResponse(
        Long id,
        String email,
        String firstName,
        String lastName,
        String city,
        Role role,
        boolean enabled,
        Instant createdAt,
        int profileCompletion,
        long assessmentCount,
        Instant lastAssessmentAt
) {

    public static AdminUserResponse from(UserProfile profile, long assessmentCount, Instant lastAssessmentAt) {
        User user = profile.getUser();
        return new AdminUserResponse(
                user.getId(), user.getEmail(),
                profile.getFirstName(), profile.getLastName(), profile.getCity(),
                user.getRole(), user.isEnabled(), user.getCreatedAt(),
                profile.getCompletionPercent(), assessmentCount, lastAssessmentAt
        );
    }
}
