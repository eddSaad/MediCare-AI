package com.medicare.backend.service;

import com.medicare.backend.dto.account.ChangePasswordRequest;
import com.medicare.backend.dto.auth.AuthResponse;
import com.medicare.backend.dto.auth.UserResponse;

/** The signed-in user's own account. */
public interface AccountService {

    UserResponse getMe();

    /** Ends every open session, and returns a new token for the current one. */
    AuthResponse changePassword(ChangePasswordRequest request);

    void deleteMyAccount();
}
