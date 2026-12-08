package com.medicare.backend.service;

import com.medicare.backend.dto.account.ChangePasswordRequest;
import com.medicare.backend.dto.auth.UserResponse;

/** The signed-in user's own account. */
public interface AccountService {

    UserResponse getMe();

    void changePassword(ChangePasswordRequest request);

    void deleteMyAccount();
}
