package com.fis.report.service.approval;

import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.springframework.beans.factory.annotation.Value;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Temporary configured-PIN verifier for the current workflow. The expected value is supplied
 * through the environment and is never logged or persisted. Replace with the signing provider's
 * credential verification when that integration is available.
 */
public class ConfiguredReportSigningCredentials implements ReportSigningCredentials {

    private final String expectedPin;
    private final MessageHelper messageHelper;

    public ConfiguredReportSigningCredentials(
            @Value("${quality-report.signing.pin:}") String expectedPin,
            MessageHelper messageHelper) {
        this.expectedPin = expectedPin;
        this.messageHelper = messageHelper;
    }

    @Override
    public void verify(String username, String pin) {
        if (expectedPin == null || expectedPin.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.sign.notConfigured"));
        }
        if (pin == null || pin.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.sign.pinRequired"));
        }

        byte[] expected = expectedPin.getBytes(StandardCharsets.UTF_8);
        byte[] supplied = pin.getBytes(StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(expected, supplied)) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.sign.pinInvalid"));
        }
    }
}
