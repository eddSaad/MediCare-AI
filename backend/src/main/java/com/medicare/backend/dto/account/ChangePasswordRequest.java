package com.medicare.backend.dto.account;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank
        @Size(min = 8, max = 100, message = "must be at least 8 characters")
        @Pattern(regexp = ".*\\d.*", message = "must contain a digit")
        String newPassword
) {
}
