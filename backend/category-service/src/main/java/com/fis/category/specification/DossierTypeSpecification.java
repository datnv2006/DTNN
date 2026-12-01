package com.fis.category.specification;

import com.fis.category.entity.DossierType;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-07-28
 */
public class DossierTypeSpecification {

    private DossierTypeSpecification() {
    }

    public static Specification<DossierType> hasCode(String code) {
        return (root, query, cb) -> {
            if (code == null || code.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("code")), "%" + code.toUpperCase() + "%");
        };
    }

    public static Specification<DossierType> hasName(String name) {
        return (root, query, cb) -> {
            if (name == null || name.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("name")), "%" + name.toUpperCase() + "%");
        };
    }

    public static Specification<DossierType> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /** Quét từ khóa trên cả mã và tên. */
    public static Specification<DossierType> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String like = "%" + keyword.toUpperCase() + "%";
            return cb.or(cb.like(cb.upper(root.get("code")), like), cb.like(cb.upper(root.get("name")), like));
        };
    }
}
