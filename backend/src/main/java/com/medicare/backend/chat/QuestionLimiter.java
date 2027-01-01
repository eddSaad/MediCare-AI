package com.medicare.backend.chat;

import com.medicare.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

/** Questions per user in a fixed window. Kept in memory: it restarts with the backend and covers one instance. */
@Component
@RequiredArgsConstructor
public class QuestionLimiter {

    private final RagProperties properties;
    private final Map<Long, Window> windows = new HashMap<>();

    public synchronized void check(Long userId) {
        Instant now = Instant.now();
        windows.values().removeIf(window -> !now.isBefore(window.end()));
        Window window = windows.getOrDefault(userId, new Window(0, now.plus(properties.limitWindow())));
        if (window.count() >= properties.maxQuestions()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_questions",
                    "Too many questions, try again in " + Math.max(1, Duration.between(now, window.end()).toMinutes()) + " min.");
        }
        windows.put(userId, new Window(window.count() + 1, window.end()));
    }

    private record Window(int count, Instant end) {}
}
