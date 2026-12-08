package com.medicare.backend.security;

import com.medicare.backend.entity.User;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/** Gives services the authenticated user, read from the JWT subject. */
@Component
@RequiredArgsConstructor
public class CurrentUser {

    private final UserRepository userRepository;

    public Long id() {
        return Long.valueOf(SecurityContextHolder.getContext().getAuthentication().getName());
    }

    /** Loads the user and rejects accounts disabled after their token was issued. */
    public User get() {
        return requireEnabled(userRepository.findById(id())
                .orElseThrow(() -> ApiException.unauthorized("Account not found")));
    }

    /** Use within a transaction to serialize account-scoped writes. */
    public User getForUpdate() {
        return requireEnabled(userRepository.findByIdForUpdate(id())
                .orElseThrow(() -> ApiException.unauthorized("Account not found")));
    }

    private User requireEnabled(User user) {
        if (!user.isEnabled()) {
            throw ApiException.forbidden("account_disabled", "This account is disabled");
        }
        return user;
    }
}
