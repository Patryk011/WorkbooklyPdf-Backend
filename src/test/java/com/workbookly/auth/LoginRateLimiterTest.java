package com.workbookly.auth;

import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("LoginRateLimiter")
class LoginRateLimiterTest {

    private SecurityProperties propertiesWithLimit(int limit) {
        return new SecurityProperties(
                "WB_SESSION",
                false,
                7,
                true,
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                "test-signed-url-secret-at-least-32-bytes",
                "Workbookly",
                5,
                15,
                limit,
                "cron-token"
        );
    }

    @Test
    @DisplayName("Should block attempts over per-minute limit and evict stale IP entries after window expires")
    void shouldEnforceLimitAndEvictStaleEntries() {
        AtomicReference<Instant> currentInstant = new AtomicReference<>(Instant.parse("2026-12-22T08:00:00Z"));
        Clock mutableClock = new Clock() {
            @Override
            public ZoneOffset getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(java.time.ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return currentInstant.get();
            }
        };

        LoginRateLimiter limiter = new LoginRateLimiter(propertiesWithLimit(3), mutableClock);

        limiter.checkAndRecord("203.0.113.10");
        limiter.checkAndRecord("203.0.113.10");
        limiter.checkAndRecord("203.0.113.10");
        limiter.checkAndRecord("203.0.113.11");

        assertThat(limiter.trackedIpCount()).isEqualTo(2);

        assertThatThrownBy(() -> limiter.checkAndRecord("203.0.113.10"))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.TOO_MANY_REQUESTS);

        currentInstant.set(Instant.parse("2026-12-22T08:01:05Z"));

        int evicted = limiter.evictStaleEntries();
        assertThat(evicted).isEqualTo(2);
        assertThat(limiter.trackedIpCount()).isZero();

        limiter.checkAndRecord("203.0.113.10");
        assertThat(limiter.trackedIpCount()).isEqualTo(1);
    }
}
