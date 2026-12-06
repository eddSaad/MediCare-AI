package com.medicare.backend.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email String email,
        @NotBlank
        @Size(min = 8, max = 100, message = "must be at least 8 characters")
        @Pattern(regexp = ".*\\d.*", message = "must contain a digit")
        String password
) {
}
