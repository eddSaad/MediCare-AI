package com.medicare.backend.dto.auth;

/** Returned after login or registration: the token to send as "Authorization: Bearer ...". */
public record AuthResponse(String token, UserResponse user) {
}
