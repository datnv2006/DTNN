package com.fis.category.specification;

import com.fis.category.entity.DocFieldKey;
import org.springframework.data.jpa.domain.Specification;

/**
 * @author system
 * @since 2026-09-22
 */
public class DocFieldKeySpecification {

    private DocFieldKeySpecification() {
    }

    /** Ô tìm kiếm nhanh: quét cả mã khoá lẫn nhãn tiếng Việt, gần đúng, không phân biệt hoa/thường. */
    public static Specification<DocFieldKey> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(
                    cb.like(cb.upper(root.get("fieldKey")), like),
                    cb.like(cb.upper(root.get("labelVi")), like)
            );
        };
    }

    public static Specification<DocFieldKey> hasDataType(String dataType) {
        return (root, query, cb) -> {
            if (dataType == null || dataType.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(cb.upper(root.get("dataType")), dataType.trim().toUpperCase());
        };
    }

    public static Specification<DocFieldKey> hasStatus(Integer status) {
        return (root, query, cb) -> {
            if (status == null) {
                return cb.conjunction();
            }
            return cb.equal(root.get("status"), status);
        };
    }
}
