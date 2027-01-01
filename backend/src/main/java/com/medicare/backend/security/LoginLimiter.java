package com.medicare.backend.security;

import com.medicare.backend.config.AppProperties;
import com.medicare.backend.exception.ApiException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Failed logins per email and client address, in a fixed window.
 * Counts any email, so the answer never shows whether the account exists.
 * Kept in memory with a maximum size: it restarts with the backend and covers one instance.
 */
@Component
@RequiredArgsConstructor
public class LoginLimiter {

    private static final int MAX_EMAIL_LENGTH = 254;

    private final AppProperties properties;
    // Oldest window first
    private final Map<String, Window> windows = new LinkedHashMap<>();

    /** Counts the attempt before the password check, so parallel requests cannot pass the limit. */
    public synchronized void attempt(String email, String address) {
        Instant now = Instant.now();
        removeExpired(now);
        String key = key(email, address);
        Window window = windows.get(key);
        if (window == null) {
            if (windows.size() >= properties.login().maxEntries()) {
                windows.remove(windows.keySet().iterator().next());
            }
            windows.put(key, new Window(1, now.plus(properties.login().window())));
            return;
        }
        if (window.count() >= properties.login().maxFailures()) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "too_many_logins", "Too many login attempts, try again later");
        }
        windows.put(key, new Window(window.count() + 1, window.end()));
    }

    /** The password was right: the previous failures no longer count. */
    public synchronized void reset(String email, String address) {
        windows.remove(key(email, address));
    }

    synchronized int size() {
        return windows.size();
    }

    // Every window lasts the same time, so the expired ones are at the start
    private void removeExpired(Instant now) {
        var iterator = windows.values().iterator();
        while (iterator.hasNext() && !now.isBefore(iterator.next().end())) {
            iterator.remove();
        }
    }

    private static String key(String email, String address) {
        String value = email.trim().toLowerCase(Locale.ROOT);
        return address + "|" + value.substring(0, Math.min(value.length(), MAX_EMAIL_LENGTH));
    }

    private record Window(int count, Instant end) {}
}
