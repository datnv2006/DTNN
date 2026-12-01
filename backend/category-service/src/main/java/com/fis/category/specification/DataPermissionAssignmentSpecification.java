package com.fis.category.specification;

import com.fis.category.entity.DataPermissionAssignment;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-08-04
 */
public class DataPermissionAssignmentSpecification {

    private DataPermissionAssignmentSpecification() {
    }

    public static Specification<DataPermissionAssignment> hasEntityName(String entityName) {
        return (root, query, cb) -> {
            if (entityName == null || entityName.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("entityName")), entityName.trim().toUpperCase());
        };
    }

    public static Specification<DataPermissionAssignment> hasSubjectType(String subjectType) {
        return (root, query, cb) -> {
            if (subjectType == null || subjectType.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("subjectType")), subjectType.trim().toUpperCase());
        };
    }

    public static Specification<DataPermissionAssignment> hasSubjectId(String subjectId) {
        return (root, query, cb) -> {
            if (subjectId == null || subjectId.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("subjectId"), subjectId.trim());
        };
    }

    public static Specification<DataPermissionAssignment> hasRuleId(Long ruleId) {
        return (root, query, cb) -> {
            if (ruleId == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("ruleId"), ruleId);
        };
    }

    public static Specification<DataPermissionAssignment> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /** Chỉ tìm theo tên rule. */
    public static Specification<DataPermissionAssignment> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            var ruleJoin = root.join("dataPermissionRule", JoinType.LEFT);
            String pattern = "%" + keyword.trim().toUpperCase() + "%";
            return cb.like(cb.upper(ruleJoin.get("ruleName")), pattern);
        };
    }
}
