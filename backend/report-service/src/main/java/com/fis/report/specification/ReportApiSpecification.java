package com.fis.report.specification;

import com.fis.report.entity.ReportApi;
import org.springframework.data.jpa.domain.Specification;

public final class ReportApiSpecification {

    private ReportApiSpecification() {
    }

    public static Specification<ReportApi> hasCode(String code) {
        return (root, query, cb) -> (code == null || code.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("code")), "%" + code.trim().toUpperCase() + "%");
    }

    public static Specification<ReportApi> hasName(String name) {
        return (root, query, cb) -> (name == null || name.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("name")), "%" + name.trim().toUpperCase() + "%");
    }

    public static Specification<ReportApi> hasType(Integer type) {
        return (root, query, cb) -> type == null ? cb.conjunction() : cb.equal(root.get("type"), type);
    }

    public static Specification<ReportApi> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<ReportApi> hasReportConnectionId(Long reportConnectionId) {
        return (root, query, cb) -> reportConnectionId == null
                ? cb.conjunction()
                : cb.equal(root.get("reportConnectionId"), reportConnectionId);
    }
}
