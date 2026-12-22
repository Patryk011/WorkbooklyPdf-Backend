package com.workbookly.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.OptionalLong;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TotpService")
class TotpServiceTest {

    private final TotpService totpService = new TotpService();

    @Test
    @DisplayName("Should generate valid Base32 secret and otpauth URI")
    void shouldGenerateSecretAndUri() {
        String secret = totpService.generateSecret();
        String uri = totpService.buildOtpAuthUri("Workbookly", "admin", secret);

        assertThat(secret).matches("^[A-Z2-7]{32}$");
        assertThat(uri)
                .startsWith("otpauth://totp/Workbookly:admin?")
                .contains("secret=" + secret)
                .contains("issuer=Workbookly");
    }

    @Test
    @DisplayName("Should verify code within plus or minus 30 seconds window and block replay")
    void shouldVerifyCodeWithinWindowAndBlockReplay() {
        String secret = totpService.generateSecret();
        Instant now = Instant.ofEpochSecond(1_700_000_010L);
        long currentStep = now.getEpochSecond() / 30L;

        String currentCode = totpService.generateCodeForTimeStep(secret, currentStep);
        String previousCode = totpService.generateCodeForTimeStep(secret, currentStep - 1);
        String nextCode = totpService.generateCodeForTimeStep(secret, currentStep + 1);
        String expiredCode = totpService.generateCodeForTimeStep(secret, currentStep - 2);

        OptionalLong firstMatch = totpService.verifyCode(secret, currentCode, now, null);
        assertThat(firstMatch).hasValue(currentStep);

        assertThat(totpService.verifyCode(secret, currentCode, now, currentStep)).isEmpty();
        assertThat(totpService.verifyCode(secret, previousCode, now, null)).hasValue(currentStep - 1);
        assertThat(totpService.verifyCode(secret, nextCode, now, currentStep)).hasValue(currentStep + 1);
        assertThat(totpService.verifyCode(secret, expiredCode, now, null)).isEmpty();
    }

    @Test
    @DisplayName("Should generate 10 unique recovery codes")
    void shouldGenerateTenUniqueRecoveryCodes() {
        List<String> codes = totpService.generateRecoveryCodes();

        assertThat(codes).hasSize(10);
        assertThat(new HashSet<>(codes)).hasSize(10);
        assertThat(codes).allSatisfy(code -> assertThat(code).matches("^[A-Z2-9]{4}-[A-Z2-9]{4}$"));
    }
}
