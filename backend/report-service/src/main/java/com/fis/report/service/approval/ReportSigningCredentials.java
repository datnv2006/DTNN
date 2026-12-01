package com.fis.report.service.approval;

/** Verifies a transient PIN without logging or persisting the credential. */
public interface ReportSigningCredentials {
    void verify(String username, String pin);
}
