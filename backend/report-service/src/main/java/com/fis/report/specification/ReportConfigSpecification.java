package com.fis.report.specification;

import com.fis.report.entity.ReportConfig;
import org.springframework.data.jpa.domain.Specification;

public final class ReportConfigSpecification {

    private ReportConfigSpecification() {
    }

    public static Specification<ReportConfig> hasCode(String code) {
        return (root, query, cb) -> (code == null || code.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("code")), "%" + code.trim().toUpperCase() + "%");
    }

    public static Specification<ReportConfig> hasName(String name) {
        return (root, query, cb) -> (name == null || name.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("name")), "%" + name.trim().toUpperCase() + "%");
    }

    public static Specification<ReportConfig> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<ReportConfig> hasGroup(Long reportGroupId) {
        return (root, query, cb) -> reportGroupId == null
                ? cb.conjunction()
                : cb.equal(root.get("reportGroupId"), reportGroupId);
    }

    public static Specification<ReportConfig> hasConnection(Long reportConnectionId) {
        return (root, query, cb) -> reportConnectionId == null
                ? cb.conjunction()
                : cb.equal(root.get("reportConnectionId"), reportConnectionId);
    }
}
