package com.medicare.backend.nutrition;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

@ConfigurationProperties(prefix = "nutrition")
public record NutritionProperties(
        boolean enabled, URI baseUrl, Duration connectTimeout, Duration readTimeout
) {}
