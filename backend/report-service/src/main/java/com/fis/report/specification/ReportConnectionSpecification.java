package com.fis.report.specification;

import com.fis.report.entity.ReportConnection;
import org.springframework.data.jpa.domain.Specification;

public final class ReportConnectionSpecification {

    private ReportConnectionSpecification() {
    }

    private static Specification<ReportConnection> like(String field, String value) {
        return (root, query, cb) -> (value == null || value.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get(field)), "%" + value.trim().toUpperCase() + "%");
    }

    public static Specification<ReportConnection> hasCode(String code) {
        return like("code", code);
    }

    public static Specification<ReportConnection> hasName(String name) {
        return like("name", name);
    }

    public static Specification<ReportConnection> hasUrl(String url) {
        return like("url", url);
    }

    public static Specification<ReportConnection> hasUsername(String username) {
        return like("username", username);
    }

    public static Specification<ReportConnection> hasDriver(String driver) {
        return like("driver", driver);
    }

    public static Specification<ReportConnection> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }
}
