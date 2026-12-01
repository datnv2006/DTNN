package com.fis.report.service.approval;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatCode;

class DeferredReportSigningCredentialsTest {

    private final DeferredReportSigningCredentials credentials = new DeferredReportSigningCredentials();

    @Test
    void acceptsDifferentUserEnteredPinsWhileProviderVerificationIsPending() {
        assertThatCode(() -> credentials.verify("tester", "personal-pin-1"))
                .doesNotThrowAnyException();
        assertThatCode(() -> credentials.verify("tester", "a-different-pin"))
                .doesNotThrowAnyException();
    }
}
