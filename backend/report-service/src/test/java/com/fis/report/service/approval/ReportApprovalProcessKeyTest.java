package com.fis.report.service.approval;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** Khoá quy trình theo cấp đơn vị lập — {@code bc-cl-{orgLevel}}. */
class ReportApprovalProcessKeyTest {

    @Test
    void thayCapDonViVaKhoDungQuyTrinhDiemKho() {
        assertThat(ReportApprovalService.processKeyFor("bc-cl-{orgLevel}", "DEPT")).isEqualTo("bc-cl-dept");
        assertThat(ReportApprovalService.processKeyFor("bc-cl-{orgLevel}", "BRANCH")).isEqualTo("bc-cl-branch");
        assertThat(ReportApprovalService.processKeyFor("bc-cl-{orgLevel}", "SITE")).isEqualTo("bc-cl-site");
        assertThat(ReportApprovalService.processKeyFor("bc-cl-{orgLevel}", "BUILDING")).isEqualTo("bc-cl-site");
    }
}
