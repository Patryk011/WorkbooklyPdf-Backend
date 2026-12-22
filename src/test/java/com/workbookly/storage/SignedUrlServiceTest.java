package com.workbookly.storage;

import com.workbookly.auth.SecurityProperties;
import com.workbookly.common.ApiException;
import com.workbookly.common.ProblemCode;
import com.workbookly.storage.dto.SignedUrlResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("SignedUrlService")
class SignedUrlServiceTest {

    private static final Instant BASE_TIME = Instant.parse("2026-12-22T00:00:00Z");

    private SignedUrlService createService(Instant now) {
        SecurityProperties props = new SecurityProperties(
                "WB_SESSION",
                false,
                7,
                true,
                "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                "unit-test-signed-url-secret-32-bytes-minimum",
                "Workbookly",
                5,
                15,
                30,
                "cron-token"
        );
        return new SignedUrlService(props, Clock.fixed(now, ZoneOffset.UTC));
    }

    @Test
    @DisplayName("Should sign storage key and extract it before expiration")
    void shouldSignAndVerifyValidToken() {
        SignedUrlService service = createService(BASE_TIME);
        String key = "users/u1/books/b1/units/unit-01.pdf";

        SignedUrlResponse signed = service.sign(key, Duration.ofSeconds(60));

        assertThat(signed.url()).startsWith("/api/files/");
        assertThat(signed.expiresAt()).isEqualTo(BASE_TIME.plusSeconds(60));

        String token = signed.url().substring("/api/files/".length());
        assertThat(service.verifyAndExtractKey(token)).isEqualTo(key);
    }

    @Test
    @DisplayName("Should reject expired token with 404 NOT_FOUND")
    void shouldRejectExpiredToken() {
        SignedUrlService signer = createService(BASE_TIME);
        SignedUrlResponse signed = signer.sign("users/u1/books/b1/media/audio.mp3", Duration.ofSeconds(60));
        String token = signed.url().substring("/api/files/".length());

        SignedUrlService verifierAfterExpiry = createService(BASE_TIME.plusSeconds(61));

        assertThatThrownBy(() -> verifierAfterExpiry.verifyAndExtractKey(token))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.NOT_FOUND);
    }

    @Test
    @DisplayName("Should reject tampered signature or malformed token")
    void shouldRejectTamperedOrMalformedToken() {
        SignedUrlService service = createService(BASE_TIME);
        SignedUrlResponse signed = service.sign("users/u1/books/b1/units/unit-01.pdf", Duration.ofSeconds(60));
        String token = signed.url().substring("/api/files/".length());
        String tampered = token.substring(0, token.length() - 2) + "AA";

        assertThatThrownBy(() -> service.verifyAndExtractKey(tampered))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.NOT_FOUND);

        assertThatThrownBy(() -> service.verifyAndExtractKey("not-a-valid-token"))
                .isInstanceOf(ApiException.class)
                .extracting("code")
                .isEqualTo(ProblemCode.NOT_FOUND);
    }
}
