package com.fis.report.specification;

import com.fis.report.entity.ReportExportHistory;
import org.springframework.data.jpa.domain.Specification;

public final class ReportExportHistorySpecification {

    private ReportExportHistorySpecification() {
    }

    public static Specification<ReportExportHistory> hasReportCode(String code) {
        return (root, query, cb) -> (code == null || code.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("reportCode")), "%" + code.trim().toUpperCase() + "%");
    }

    public static Specification<ReportExportHistory> hasReportName(String name) {
        return (root, query, cb) -> (name == null || name.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("reportName")), "%" + name.trim().toUpperCase() + "%");
    }

    public static Specification<ReportExportHistory> hasNote(String note) {
        return (root, query, cb) -> (note == null || note.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("note")), "%" + note.trim().toUpperCase() + "%");
    }

    public static Specification<ReportExportHistory> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<ReportExportHistory> hasReportConfigId(Long reportConfigId) {
        return (root, query, cb) -> reportConfigId == null ? cb.conjunction() : cb.equal(root.get("reportConfigId"), reportConfigId);
    }

    /** Chỉ lịch sử của một người dùng (chống xem lịch sử của người khác). */
    public static Specification<ReportExportHistory> hasUserName(String userName) {
        return (root, query, cb) -> (userName == null || userName.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("userName"), userName);
    }
}
