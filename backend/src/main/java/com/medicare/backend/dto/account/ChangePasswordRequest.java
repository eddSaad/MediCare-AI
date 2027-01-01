package com.medicare.backend.dto.account;

import com.medicare.backend.validation.MaxBytes;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ChangePasswordRequest(
        @NotBlank String currentPassword,
        @NotBlank
        @Size(min = 8, message = "must be at least 8 characters")
        @MaxBytes(72)
        @Pattern(regexp = ".*\\d.*", message = "must contain a digit")
        String newPassword
) {
}
