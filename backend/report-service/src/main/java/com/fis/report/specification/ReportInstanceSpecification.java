package com.fis.report.specification;

import com.fis.report.entity.ReportInstance;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;
import jakarta.persistence.criteria.Predicate;

/** Điều kiện lọc lưới bản báo cáo. Mỗi method guard null → trả no-op để ghép .and() an toàn. */
public final class ReportInstanceSpecification {

    private ReportInstanceSpecification() {
    }

    public static Specification<ReportInstance> hasIds(List<Long> ids) {
        return (root, query, cb) -> {
            if (ids == null) return cb.conjunction();
            if (ids.isEmpty()) return cb.disjunction();
            List<Predicate> batches = new ArrayList<>();
            for (int i = 0; i < ids.size(); i += 900) batches.add(root.get("reportInstanceId").in(ids.subList(i, Math.min(ids.size(), i + 900))));
            return cb.or(batches.toArray(Predicate[]::new));
        };
    }

    public static Specification<ReportInstance> hasReportConfigId(Long id) {
        return (root, query, cb) -> id == null ? cb.conjunction() : cb.equal(root.get("reportConfigId"), id);
    }

    public static Specification<ReportInstance> hasReportCode(String code) {
        return (root, query, cb) -> (code == null || code.isBlank())
                ? cb.conjunction()
                : cb.like(cb.upper(root.get("reportCode")), "%" + code.toUpperCase() + "%");
    }

    public static Specification<ReportInstance> hasOrgId(Long orgId) {
        return (root, query, cb) -> orgId == null ? cb.conjunction() : cb.equal(root.get("orgId"), orgId);
    }

    public static Specification<ReportInstance> hasPeriodType(String periodType) {
        return (root, query, cb) -> (periodType == null || periodType.isBlank())
                ? cb.conjunction()
                : cb.equal(cb.upper(root.get("periodType")), periodType.toUpperCase());
    }

    public static Specification<ReportInstance> hasTime(LocalDate time) {
        return (root, query, cb) -> time == null ? cb.conjunction() : cb.equal(root.get("time"), time);
    }

    public static Specification<ReportInstance> hasApprovalStatus(String status) {
        return (root, query, cb) -> (status == null || status.isBlank())
                ? cb.conjunction()
                : cb.equal(root.get("approvalStatus"), status);
    }
}
