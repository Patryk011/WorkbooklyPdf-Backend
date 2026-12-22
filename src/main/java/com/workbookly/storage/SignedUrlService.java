package com.workbookly.storage;

import com.workbookly.auth.SecurityProperties;
import com.workbookly.common.ApiException;
import com.workbookly.storage.dto.SignedUrlResponse;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;

@Service
public class SignedUrlService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String PAYLOAD_SEPARATOR = "\n";

    private final byte[] secretBytes;
    private final Clock clock;

    public SignedUrlService(SecurityProperties properties, Clock clock) {
        String secret = properties.signedUrlSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("app.security.signed-url-secret must be configured");
        }
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.clock = clock;
    }

    public SignedUrlResponse sign(String storageKey, Duration ttl) {
        Instant expiresAt = Instant.now(clock).plus(ttl);
        String payload = storageKey + PAYLOAD_SEPARATOR + expiresAt.getEpochSecond();
        String encodedPayload = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(StandardCharsets.UTF_8));
        String signature = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(hmac(encodedPayload.getBytes(StandardCharsets.UTF_8)));
        String token = encodedPayload + "." + signature;
        return new SignedUrlResponse("/api/files/" + token, expiresAt);
    }

    public String verifyAndExtractKey(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.notFound("File not found");
        }
        int dotIndex = token.indexOf('.');
        if (dotIndex <= 0 || dotIndex >= token.length() - 1) {
            throw ApiException.notFound("File not found");
        }
        String encodedPayload = token.substring(0, dotIndex);
        String encodedSignature = token.substring(dotIndex + 1);
        byte[] providedSig;
        try {
            providedSig = Base64.getUrlDecoder().decode(encodedSignature);
        } catch (IllegalArgumentException ex) {
            throw ApiException.notFound("File not found");
        }
        byte[] expectedSig = hmac(encodedPayload.getBytes(StandardCharsets.UTF_8));
        if (!MessageDigest.isEqual(providedSig, expectedSig)) {
            throw ApiException.notFound("File not found");
        }
        String payload;
        try {
            payload = new String(Base64.getUrlDecoder().decode(encodedPayload), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ex) {
            throw ApiException.notFound("File not found");
        }
        String[] parts = payload.split(PAYLOAD_SEPARATOR, 2);
        if (parts.length != 2) {
            throw ApiException.notFound("File not found");
        }
        long expiresEpochSec;
        try {
            expiresEpochSec = Long.parseLong(parts[1]);
        } catch (NumberFormatException ex) {
            throw ApiException.notFound("File not found");
        }
        if (Instant.now(clock).getEpochSecond() > expiresEpochSec) {
            throw ApiException.notFound("Signed link expired");
        }
        return parts[0];
    }

    private byte[] hmac(byte[] data) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secretBytes, HMAC_ALGORITHM));
            return mac.doFinal(data);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("HMAC-SHA256 unavailable", ex);
        }
    }
}
