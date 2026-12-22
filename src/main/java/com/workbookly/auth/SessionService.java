package com.workbookly.auth;

import com.workbookly.user.AppUser;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class SessionService {

    private static final int TOKEN_BYTES = 32;
    private static final Duration REFRESH_THRESHOLD = Duration.ofMinutes(5);

    private final UserSessionRepository sessionRepository;
    private final SecurityProperties properties;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    public SessionService(
            UserSessionRepository sessionRepository,
            SecurityProperties properties,
            Clock clock
    ) {
        this.sessionRepository = sessionRepository;
        this.properties = properties;
        this.clock = clock;
    }

    @Transactional
    public ResponseCookie createSession(AppUser user, boolean fullyAuthenticated, String previousRawToken) {
        invalidateRawToken(previousRawToken);
        String rawToken = generateRawToken();
        String tokenHash = hashToken(rawToken);
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(Duration.ofDays(properties.sessionTtlDays()));
        sessionRepository.save(new UserSession(tokenHash, user, fullyAuthenticated, now, expiresAt));
        return buildCookie(rawToken, Duration.ofDays(properties.sessionTtlDays()));
    }

    @Transactional
    public ResponseCookie rotateSession(AppUser user, boolean fullyAuthenticated, String previousTokenHash) {
        if (previousTokenHash != null && !previousTokenHash.isBlank()) {
            sessionRepository.deleteById(previousTokenHash);
        }
        String rawToken = generateRawToken();
        String tokenHash = hashToken(rawToken);
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(Duration.ofDays(properties.sessionTtlDays()));
        sessionRepository.save(new UserSession(tokenHash, user, fullyAuthenticated, now, expiresAt));
        return buildCookie(rawToken, Duration.ofDays(properties.sessionTtlDays()));
    }

    @Transactional
    public ResponseCookie invalidateSession(String rawToken) {
        invalidateRawToken(rawToken);
        return buildCookie("", Duration.ZERO);
    }

    @Transactional
    public Optional<AuthenticatedUser> resolveSession(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return Optional.empty();
        }
        String tokenHash = hashToken(rawToken);
        Optional<UserSession> found = sessionRepository.findWithUserById(tokenHash);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        UserSession session = found.get();
        Instant now = Instant.now(clock);
        if (session.isExpired(now)) {
            sessionRepository.delete(session);
            return Optional.empty();
        }
        if (Duration.between(session.getLastAccessedAt(), now).compareTo(REFRESH_THRESHOLD) > 0) {
            session.touch(now, now.plus(Duration.ofDays(properties.sessionTtlDays())));
        }
        return Optional.of(AuthenticatedUser.from(
                session.getUser(),
                properties.totpRequired(),
                session.isFullyAuthenticated(),
                tokenHash
        ));
    }

    @Transactional
    public void purgeExpiredSessions() {
        sessionRepository.deleteByExpiresAtBefore(Instant.now(clock));
    }

    public String cookieName() {
        return properties.cookieName();
    }

    private void invalidateRawToken(String rawToken) {
        if (rawToken != null && !rawToken.isBlank()) {
            sessionRepository.deleteById(hashToken(rawToken));
        }
    }

    private ResponseCookie buildCookie(String value, Duration maxAge) {
        return ResponseCookie.from(properties.cookieName(), value)
                .httpOnly(true)
                .secure(properties.cookieSecure())
                .sameSite("Strict")
                .path("/")
                .maxAge(maxAge)
                .build();
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashed);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
