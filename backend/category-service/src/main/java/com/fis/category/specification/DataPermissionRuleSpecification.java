package com.fis.category.specification;

import com.fis.category.entity.DataPermissionRule;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-08-04
 */
public class DataPermissionRuleSpecification {

    private DataPermissionRuleSpecification() {
    }

    public static Specification<DataPermissionRule> hasEntityName(String entityName) {
        return (root, query, cb) -> {
            if (entityName == null || entityName.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("entityName")), entityName.trim().toUpperCase());
        };
    }

    public static Specification<DataPermissionRule> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /** Chỉ tìm theo tên rule. */
    public static Specification<DataPermissionRule> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String pattern = "%" + keyword.trim().toUpperCase() + "%";
            return cb.like(cb.upper(root.get("ruleName")), pattern);
        };
    }
}
