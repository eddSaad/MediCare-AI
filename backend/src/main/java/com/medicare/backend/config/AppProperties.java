package com.medicare.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.List;

/** Settings under "app" in application.yml. */
@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, Cors cors, Admin admin, Login login) {

    public record Jwt(String secret, Duration expiration) {
    }

    public record Cors(List<String> allowedOrigins) {
    }

    public record Admin(String email, String password) {
    }

    /** Failed logins allowed per email and address. maxEntries bounds the memory used to count them. */
    public record Login(int maxFailures, Duration window, int maxEntries) {
    }
}
