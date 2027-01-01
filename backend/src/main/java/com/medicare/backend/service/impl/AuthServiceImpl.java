package com.medicare.backend.service.impl;

import com.medicare.backend.dto.auth.AuthResponse;
import com.medicare.backend.dto.auth.LoginRequest;
import com.medicare.backend.dto.auth.RegisterRequest;
import com.medicare.backend.dto.auth.UserResponse;
import com.medicare.backend.entity.User;
import com.medicare.backend.entity.UserProfile;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.repository.UserRepository;
import com.medicare.backend.security.LoginLimiter;
import com.medicare.backend.security.TokenService;
import com.medicare.backend.service.AuthService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final UserProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final LoginLimiter loginLimiter;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("email_taken", "An account already exists for this email");
        }
        User user = userRepository.save(new User(email, passwordEncoder.encode(request.password()), Role.USER));
        // Every user gets an empty profile, completed later
        profileRepository.save(new UserProfile(user));
        return toAuthResponse(user);
    }

    @Override
    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request, String clientAddress) {
        loginLimiter.attempt(request.email(), clientAddress);
        User user = userRepository.findByEmailIgnoreCase(request.email().trim())
                .filter(u -> passwordEncoder.matches(request.password(), u.getPassword()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        loginLimiter.reset(request.email(), clientAddress);
        if (!user.isEnabled()) {
            throw ApiException.forbidden("account_disabled", "This account is disabled");
        }
        return toAuthResponse(user);
    }

    @Override
    public void requestPasswordReset(String email) {
        // No mail server yet: the request is only logged. The answer never reveals if the account exists.
        log.info("Password reset requested");
    }

    private AuthResponse toAuthResponse(User user) {
        return new AuthResponse(tokenService.generate(user), UserResponse.from(user));
    }
}
