package com.fis.category.specification;

import com.fis.category.entity.Warehouse;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-07-21
 */
public class WarehouseSpecification {

    private WarehouseSpecification() {
    }

    /**
     * Tìm kiếm theo mã kho (không phân biệt hoa/thường, phân biệt dấu tiếng Việt theo Rule §11.6).
     */
    public static Specification<Warehouse> hasCode(String code) {
        return (root, query, cb) -> {
            if (code == null || code.trim().isEmpty()) {
                return cb.conjunction();
            }
            String sanitized = code.trim().replaceAll("\\s+", " ").toUpperCase();
            return cb.like(cb.upper(root.get("code")), "%" + sanitized + "%");
        };
    }

    /**
     * Tìm kiếm theo tên kho (không phân biệt hoa/thường, phân biệt dấu tiếng Việt theo Rule §11.6).
     * Ví dụ: gõ "kho" không tìm thấy "Kho thóc", bắt buộc gõ đúng dấu "thóc" hoặc "kho thóc".
     */
    public static Specification<Warehouse> hasName(String name) {
        return (root, query, cb) -> {
            if (name == null || name.trim().isEmpty()) {
                return cb.conjunction();
            }
            String sanitized = name.trim().replaceAll("\\s+", " ").toUpperCase();
            return cb.like(cb.upper(root.get("name")), "%" + sanitized + "%");
        };
    }

    public static Specification<Warehouse> hasLevel(String whLevel) {
        return (root, query, cb) -> {
            if (whLevel == null || whLevel.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("whLevel"), whLevel.trim());
        };
    }

    public static Specification<Warehouse> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }

    /**
     * Quét từ khóa trên cả mã và tên (không phân biệt hoa/thường, phân biệt dấu tiếng Việt theo Rule §11.6).
     * Gõ "cục" sẽ khớp "Cục Dự Trữ", nhưng gõ "cuc" sẽ không khớp.
     */
    public static Specification<Warehouse> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String sanitized = keyword.trim().replaceAll("\\s+", " ").toUpperCase();
            String like = "%" + sanitized + "%";
            return cb.or(
                cb.like(cb.upper(root.get("code")), like),
                cb.like(cb.upper(root.get("name")), like)
            );
        };
    }
}
