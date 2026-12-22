package com.workbookly.auth;

import com.workbookly.common.ApiException;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Component
public class LoginRateLimiter {

    private static final long WINDOW_SECONDS = 60L;
    private static final int MAX_TRACKED_IPS = 50_000;

    private final SecurityProperties properties;
    private final Clock clock;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();

    public LoginRateLimiter(SecurityProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    public void checkAndRecord(String clientIp) {
        if (attemptsByIp.size() >= MAX_TRACKED_IPS) {
            evictStaleEntries();
        }
        String key = (clientIp == null || clientIp.isBlank()) ? "unknown" : clientIp;
        Instant now = Instant.now(clock);
        Instant cutoff = now.minusSeconds(WINDOW_SECONDS);
        AtomicBoolean exceeded = new AtomicBoolean(false);

        attemptsByIp.compute(key, (ignored, existing) -> {
            Deque<Instant> timestamps = existing != null ? existing : new ArrayDeque<>();
            while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= properties.rateLimitPerMinute()) {
                exceeded.set(true);
                return timestamps;
            }
            timestamps.addLast(now);
            return timestamps;
        });

        if (exceeded.get()) {
            throw ApiException.tooManyRequests("Too many authentication attempts, please retry later");
        }
    }

    public int evictStaleEntries() {
        Instant cutoff = Instant.now(clock).minusSeconds(WINDOW_SECONDS);
        int[] evicted = {0};
        for (String ip : attemptsByIp.keySet()) {
            attemptsByIp.computeIfPresent(ip, (ignored, timestamps) -> {
                while (!timestamps.isEmpty() && timestamps.peekFirst().isBefore(cutoff)) {
                    timestamps.pollFirst();
                }
                if (timestamps.isEmpty()) {
                    evicted[0]++;
                    return null;
                }
                return timestamps;
            });
        }
        return evicted[0];
    }

    public int trackedIpCount() {
        return attemptsByIp.size();
    }

    public void reset() {
        attemptsByIp.clear();
    }
}
