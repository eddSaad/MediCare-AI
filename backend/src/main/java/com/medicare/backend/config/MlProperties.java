package com.medicare.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** Settings under "ml": how to reach the model service. */
@ConfigurationProperties(prefix = "ml")
public record MlProperties(String mode, String baseUrl, String predictPath, Duration timeout) {
}
