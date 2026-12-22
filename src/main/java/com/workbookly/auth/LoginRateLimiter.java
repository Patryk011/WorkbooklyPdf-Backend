package com.workbookly.auth;

import com.workbookly.common.ApiException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class LoginRateLimiter {

    private static final long WINDOW_SECONDS = 60L;

    private final SecurityProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    public LoginRateLimiter(SecurityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void checkAndRecord(String clientIp) {
        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp;
        Instant now = Instant.now(clock);
        Instant cutoff = now.minusSeconds(WINDOW_SECONDS);

        Deque<Instant> timestamps = attemptsByIp.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= properties.rateLimitPerMinute()) {
                throw ApiException.tooManyRequests("Too many authentication attempts, please retry later");
            }
            timestamps.addLast(now);
        }
    }

    public void reset() {
        attemptsByIp.clear();
    }
}
