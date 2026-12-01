package com.fis.audit.specification;

import com.fis.audit.entity.AuditClientApp;
import com.fis.audit.model.request.AuditClientAppFilterRequest;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện tìm kiếm động cho {@link AuditClientApp}: từ khóa (appCode HOẶC appName, chứa, không
 * phân biệt hoa thường) và trạng thái.
 *
 * @since 16/10/2026
 */
public final class AuditClientAppSpecification {

    private AuditClientAppSpecification() {
    }

    public static Specification<AuditClientApp> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.isBlank()) {
                return cb.conjunction();
            }
            String like = "%" + keyword.trim().toUpperCase() + "%";
            return cb.or(cb.like(cb.upper(root.get("appCode")), like),
                    cb.like(cb.upper(root.get("appName")), like));
        };
    }

    public static Specification<AuditClientApp> hasStatus(Integer status) {
        return (root, query, cb) -> status == null ? cb.conjunction() : cb.equal(root.get("status"), status);
    }

    public static Specification<AuditClientApp> build(AuditClientAppFilterRequest filter) {
        if (filter == null) {
            return Specification.unrestricted();
        }
        return hasKeyword(filter.getKeyword()).and(hasStatus(filter.getStatus()));
    }
}
