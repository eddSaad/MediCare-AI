package com.medicare.backend.service.impl;

import com.medicare.backend.dto.account.ChangePasswordRequest;
import com.medicare.backend.dto.auth.AuthResponse;
import com.medicare.backend.dto.auth.UserResponse;
import com.medicare.backend.entity.User;
import com.medicare.backend.exception.ValidationException;
import com.medicare.backend.repository.UserRepository;
import com.medicare.backend.security.CurrentUser;
import com.medicare.backend.security.TokenService;
import com.medicare.backend.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AccountServiceImpl implements AccountService {

    private final CurrentUser currentUser;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    @Override
    @Transactional(readOnly = true)
    public UserResponse getMe() {
        return UserResponse.from(currentUser.get());
    }

    @Override
    @Transactional
    public AuthResponse changePassword(ChangePasswordRequest request) {
        User user = currentUser.getForUpdate();
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw ValidationException.of("currentPassword", "mismatch", "Current password is incorrect");
        }
        user.setPassword(passwordEncoder.encode(request.newPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        return new AuthResponse(tokenService.generate(user), UserResponse.from(user));
    }

    @Override
    @Transactional
    public void deleteMyAccount() {
        // Profile, health records, lab tests and assessments are removed by the database (ON DELETE CASCADE)
        userRepository.delete(currentUser.get());
    }
}
