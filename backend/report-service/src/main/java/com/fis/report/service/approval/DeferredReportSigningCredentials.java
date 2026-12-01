package com.fis.report.service.approval;

import org.springframework.stereotype.Component;

/**
 * Temporary pass-through until the identity verification service is available.
 * Keep PIN validation in the workflow boundary and replace this verifier when that service is integrated.
 */
@Component
public class DeferredReportSigningCredentials implements ReportSigningCredentials {

    @Override
    public void verify(String username, String pin) {
        // Deliberately accept the entered PIN during the initial signing rollout.
    }
}
