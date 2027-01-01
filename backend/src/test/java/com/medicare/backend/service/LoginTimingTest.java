package com.medicare.backend.service;

import com.medicare.backend.dto.auth.LoginRequest;
import com.medicare.backend.entity.User;
import com.medicare.backend.entity.enums.Role;
import com.medicare.backend.exception.ApiException;
import com.medicare.backend.repository.UserProfileRepository;
import com.medicare.backend.repository.UserRepository;
import com.medicare.backend.security.LoginLimiter;
import com.medicare.backend.security.TokenService;
import com.medicare.backend.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** A missing account costs the same password check as an existing one. Checks the work done, not the clock. */
class LoginTimingTest {

    @Test
    void oneBcryptCheckOfTheSameCostRunsInBothCases() {
        PasswordEncoder encoder = spy(new BCryptPasswordEncoder());
        UserRepository users = mock(UserRepository.class);
        String hash = encoder.encode("Password1");
        when(users.findByEmailIgnoreCase("known@example.test")).thenReturn(Optional.of(new User("known@example.test", hash, Role.USER)));
        var service = new AuthServiceImpl(users, mock(UserProfileRepository.class), encoder, mock(TokenService.class), mock(LoginLimiter.class));

        for (String email : new String[]{"known@example.test", "unknown@example.test"}) {
            assertThatThrownBy(() -> service.login(new LoginRequest(email, "Wrong1234"), "127.0.0.1"))
                    .isInstanceOf(ApiException.class).hasMessage("Invalid email or password");
        }

        var hashes = ArgumentCaptor.forClass(String.class);
        verify(encoder, times(2)).matches(eq("Wrong1234"), hashes.capture());
        assertThat(hashes.getAllValues().getFirst()).isEqualTo(hash);
        // Same algorithm and cost ("$2a$10$"), another hash
        assertThat(hashes.getAllValues().getLast()).startsWith(hash.substring(0, 7)).isNotEqualTo(hash).hasSize(hash.length());
    }
}
