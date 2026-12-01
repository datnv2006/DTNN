package com.fis.category.specification;

import com.fis.category.entity.DocType;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-07-28
 */
public class DocTypeSpecification {

    private DocTypeSpecification() {
    }

    public static Specification<DocType> hasCode(String code) {
        return (root, query, cb) -> {
            if (code == null || code.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("code")), "%" + code.toUpperCase() + "%");
        };
    }

    public static Specification<DocType> hasName(String name) {
        return (root, query, cb) -> {
            if (name == null || name.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.like(cb.upper(root.get("name")), "%" + name.toUpperCase() + "%");
        };
    }

    public static Specification<DocType> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /** Bộ lọc "Tác động kho" ở màn danh sách (đặc tả mục 6). */
    public static Specification<DocType> hasStockEffect(String stockEffect) {
        return (root, query, cb) -> {
            if (stockEffect == null || stockEffect.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("stockEffect")), stockEffect.trim().toUpperCase());
        };
    }

    public static Specification<DocType> hasDocGroup(String docGroup) {
        return (root, query, cb) -> {
            if (docGroup == null || docGroup.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("docGroup")), docGroup.trim().toUpperCase());
        };
    }

    /** Quét từ khóa trên mã, tên và ký hiệu. */
    public static Specification<DocType> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }

            String like = "%" + keyword.trim().toUpperCase() + "%";

            return cb.or(
                    cb.like(cb.upper(root.get("code")), like),
                    cb.like(cb.upper(root.get("name")), like)
            );
        };
    }
}
