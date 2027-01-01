package com.medicare.backend.controller;

import com.medicare.backend.dto.account.ChangePasswordRequest;
import com.medicare.backend.dto.auth.AuthResponse;
import com.medicare.backend.dto.auth.UserResponse;
import com.medicare.backend.service.AccountService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** The signed-in user's account. */
@RestController
@RequestMapping("/api/account")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accountService;

    @GetMapping
    public UserResponse me() {
        return accountService.getMe();
    }

    @PutMapping("/password")
    public AuthResponse changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return accountService.changePassword(request);
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAccount() {
        accountService.deleteMyAccount();
    }
}
