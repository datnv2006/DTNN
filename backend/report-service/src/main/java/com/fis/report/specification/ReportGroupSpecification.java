package com.fis.report.specification;

import com.fis.report.entity.ReportGroup;
import org.springframework.data.jpa.domain.Specification;

/**
 * Bộ lọc động cho tìm kiếm nhóm báo cáo.
 */
public final class ReportGroupSpecification {

    private ReportGroupSpecification() {
    }

    public static Specification<ReportGroup> hasCode(String code) {
        return (root, query, cb) -> (code == null || code.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("code")), "%" + code.trim().toUpperCase() + "%");
    }

    public static Specification<ReportGroup> hasName(String name) {
        return (root, query, cb) -> (name == null || name.trim().isEmpty())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("name")), "%" + name.trim().toUpperCase() + "%");
    }

    public static Specification<ReportGroup> hasStatus(Integer status) {
        return (root, query, cb) -> status == null
                ? cb.conjunction()
                : cb.equal(root.get("status"), status);
    }
}
