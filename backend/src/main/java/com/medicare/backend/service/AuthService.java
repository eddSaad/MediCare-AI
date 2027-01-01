package com.medicare.backend.service;

import com.medicare.backend.dto.auth.AuthResponse;
import com.medicare.backend.dto.auth.LoginRequest;
import com.medicare.backend.dto.auth.RegisterRequest;

public interface AuthService {

    AuthResponse register(RegisterRequest request);

    AuthResponse login(LoginRequest request, String clientAddress);

    void requestPasswordReset(String email);
}
