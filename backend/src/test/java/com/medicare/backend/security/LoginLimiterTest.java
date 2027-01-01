package com.medicare.backend.security;

import com.medicare.backend.config.AppProperties;
import com.medicare.backend.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LoginLimiterTest {

    @Test
    void itsSizeIsBounded() {
        LoginLimiter limiter = limiter(Duration.ofMinutes(15), 100);
        for (int i = 0; i < 1000; i++) {
            limiter.attempt("user" + i + "@example.test", "127.0.0.1");
        }
        assertThat(limiter.size()).isEqualTo(100);
    }

    @Test
    void aVeryLongEmailIsCut() {
        LoginLimiter limiter = limiter(Duration.ofMinutes(15), 100);
        limiter.attempt("a".repeat(300), "127.0.0.1");
        limiter.attempt("a".repeat(100_000), "127.0.0.1");
        assertThat(limiter.size()).isEqualTo(1);
    }

    @Test
    void theLimitEndsWithTheWindow() throws InterruptedException {
        LoginLimiter limiter = limiter(Duration.ofMillis(200), 100);
        limiter.attempt("a@example.test", "127.0.0.1");
        limiter.attempt("a@example.test", "127.0.0.1");
        assertThatThrownBy(() -> limiter.attempt("a@example.test", "127.0.0.1")).isInstanceOf(ApiException.class);

        Thread.sleep(250);
        assertThatNoException().isThrownBy(() -> limiter.attempt("a@example.test", "127.0.0.1"));
    }

    private static LoginLimiter limiter(Duration window, int maxEntries) {
        return new LoginLimiter(new AppProperties(null, null, null, new AppProperties.Login(2, window, maxEntries)));
    }
}
