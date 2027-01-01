package com.medicare.backend.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;

/** Settings under "rag": how to reach the service that answers from the guide, and the limit per user. */
@ConfigurationProperties(prefix = "rag")
public record RagProperties(
        URI baseUrl, Duration connectTimeout, Duration readTimeout, int maxQuestions, Duration limitWindow
) {}
