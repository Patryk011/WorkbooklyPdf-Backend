package com.workbookly.auth;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("TotpCryptoService")
class TotpCryptoServiceTest {

    private static final String TEST_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

    @Test
    @DisplayName("Should encrypt and decrypt TOTP secret with random IV")
    void shouldEncryptAndDecryptWithRandomIv() {
        SecurityProperties props = new SecurityProperties(
                "WB_SESSION", false, 7, true, TEST_KEY, "secret", "Workbookly", 5, 15, 30, "cron"
        );
        TotpCryptoService crypto = new TotpCryptoService(props);

        String encrypted1 = crypto.encrypt("JBSWY3DPEHPK3PXP");
        String encrypted2 = crypto.encrypt("JBSWY3DPEHPK3PXP");

        assertThat(encrypted1).isNotEqualTo(encrypted2);
        assertThat(crypto.decrypt(encrypted1)).isEqualTo("JBSWY3DPEHPK3PXP");
        assertThat(crypto.decrypt(encrypted2)).isEqualTo("JBSWY3DPEHPK3PXP");
    }
}
