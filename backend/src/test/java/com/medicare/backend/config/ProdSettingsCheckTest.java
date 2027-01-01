package com.medicare.backend.config;

import com.medicare.backend.BackendApplication;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProdSettingsCheckTest {

    @Test
    void theApplicationRefusesToStartWithoutSecrets() {
        // Empty values hide the variables of the computer that runs the test
        assertThatThrownBy(() -> SpringApplication.run(BackendApplication.class, "--spring.profiles.active=prod",
                "--JWT_SECRET=", "--DB_PASSWORD=", "--ADMIN_EMAIL=", "--ADMIN_PASSWORD=", "--CORS_ORIGINS=", "--TRUSTED_PROXY="))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Production settings refused: JWT_SECRET is missing; ADMIN_PASSWORD is missing; "
                        + "ADMIN_EMAIL is missing; DB_PASSWORD is missing; CORS_ORIGINS is missing; TRUSTED_PROXY is missing");
    }

    @ParameterizedTest
    @CsvSource({
            "app.jwt.secret, dev-only-secret-change-me-please-32chars-min, JWT_SECRET is a known default value",
            "app.jwt.secret, docker-dev-secret-change-me-32-characters, JWT_SECRET is a known default value",
            "app.jwt.secret, change-me-with-at-least-32-characters, JWT_SECRET is a known default value",
            "app.jwt.secret, only-31-characters-in-this-one-, JWT_SECRET is shorter than 32 characters",
            "app.admin.password, Admin12345, ADMIN_PASSWORD is a known default value",
            "app.admin.password, Short-12345, ADMIN_PASSWORD is shorter than 12 characters",
            "app.admin.password, 0123456789012345678901234567890123456789012345678901234567890123456789012, ADMIN_PASSWORD is longer than 72 bytes",
            "spring.datasource.password, medicare, DB_PASSWORD is a known default value",
    })
    void aKnownOrShortSecretIsRefused(String property, String value, String problem) {
        // The message names the setting, never its value
        assertThatThrownBy(() -> check(validSettings().withProperty(property, value)))
                .hasMessageContaining(problem).hasMessageNotContaining(value);
    }

    @Test
    void completeSettingsAreAccepted() {
        assertThatNoException().isThrownBy(() -> check(validSettings()));
    }

    private static MockEnvironment validSettings() {
        return new MockEnvironment()
                .withProperty("app.jwt.secret", "a-test-secret-of-at-least-32-characters")
                .withProperty("app.admin.email", "owner@example.test")
                .withProperty("app.admin.password", "Long-password-1")
                .withProperty("spring.datasource.password", "another-test-value")
                .withProperty("app.cors.allowed-origins", "https://example.test")
                .withProperty("server.tomcat.remoteip.internal-proxies", "172.30.0.2");
    }

    private static void check(MockEnvironment environment) {
        var check = new ProdSettingsCheck();
        check.setEnvironment(environment);
        check.postProcessBeanFactory(null);
    }
}
