package com.fis.category.specification;

import com.fis.category.entity.MenuItem;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện lọc cho màn Menu (MENU_ITEM).
 *
 * @author system
 * @since 2026-09-24
 */
public class MenuItemSpecification {

    private static final String PARENT_CODE = "parentCode";

    private MenuItemSpecification() {
    }

    public static Specification<MenuItem> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("menuCode")), like),
                    cb.like(cb.upper(root.get("label")), like)
            );
        };
    }

    public static Specification<MenuItem> hasCode(String code) {
        return (root, query, cb) -> {
            if (code == null || code.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("menuCode")), "%" + code.trim().toUpperCase() + "%");
        };
    }

    public static Specification<MenuItem> hasLabel(String label) {
        return (root, query, cb) -> {
            if (label == null || label.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("label")), "%" + label.trim().toUpperCase() + "%");
        };
    }

    public static Specification<MenuItem> hasModuleCode(String moduleCode) {
        return (root, query, cb) -> {
            if (moduleCode == null || moduleCode.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("moduleCode"), moduleCode.trim());
        };
    }

    public static Specification<MenuItem> hasParentCode(String parentCode) {
        return (root, query, cb) -> {
            if (parentCode == null || parentCode.trim().isEmpty()) {
                return cb.conjunction();
            }
            if ("ROOT".equalsIgnoreCase(parentCode.trim()) || "—".equals(parentCode.trim())) {
                return cb.or(cb.isNull(root.get(PARENT_CODE)), cb.equal(root.get(PARENT_CODE), ""));
            }
            return cb.equal(root.get(PARENT_CODE), parentCode.trim());
        };
    }

    public static Specification<MenuItem> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    public static Specification<MenuItem> isRootOnly(Boolean rootOnly) {
        return (root, query, cb) -> {
            if (rootOnly == null || !rootOnly) {
                return cb.conjunction();
            }
            return cb.or(cb.isNull(root.get(PARENT_CODE)), cb.equal(root.get(PARENT_CODE), ""));
        };
    }
}
