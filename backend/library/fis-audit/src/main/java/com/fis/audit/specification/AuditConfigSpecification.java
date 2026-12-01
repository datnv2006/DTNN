package com.fis.audit.specification;

import com.fis.audit.entity.AuditConfig;
import com.fis.audit.model.request.AuditConfigFilterRequest;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

/**
 * Specification build điều kiện tìm kiếm động cho cấu hình audit - màn S11.
 * Áp trên entity dùng chung {@link AuditConfig} (module common); lọc theo từ khóa
 * (entityName HOẶC tableName, không phân biệt hoa thường) và công tắc tổng enabled.
 *
 * @author system
 * @since 2026-07-01
 */
public class AuditConfigSpecification {

    private AuditConfigSpecification() {
    }

    // Lọc theo từ khóa: khớp entityName HOẶC tableName (upper-case, LIKE). Rỗng -> không lọc
    public static Specification<AuditConfig> hasKeyword(String keyword) {
        return (root, query, cb) -> {
            if (keyword == null || keyword.trim().isEmpty()) {
                return cb.conjunction();
            }
            String likePattern = "%" + keyword.trim().toUpperCase() + "%";
            Predicate byEntity = cb.like(cb.upper(root.get("entityName")), likePattern);
            Predicate byTable = cb.like(cb.upper(root.get("tableName")), likePattern);
            return cb.or(byEntity, byTable);
        };
    }

    // Lọc theo công tắc tổng enabled ('Y'/'N'): khớp chính xác. Rỗng -> không lọc
    public static Specification<AuditConfig> hasEnabled(String enabled) {
        return (root, query, cb) -> {
            if (enabled == null || enabled.trim().isEmpty()) {
                return cb.conjunction();
            }
            return cb.equal(root.get("enabled"), enabled.trim().toUpperCase());
        };
    }

    /**
     * Kết hợp AND các điều kiện lọc từ {@link AuditConfigFilterRequest}.
     * Tách từng bước thành biến trung gian có tên để dễ đọc và đặt breakpoint.
     *
     * @param filter điều kiện lọc (có thể null)
     * @return Specification tổng hợp
     */
    public static Specification<AuditConfig> build(AuditConfigFilterRequest filter) {
        if (filter == null) {
            return Specification.unrestricted();
        }
        // Điều kiện lọc theo từ khóa (entityName hoặc tableName)
        Specification<AuditConfig> byKeyword = hasKeyword(filter.getKeyword());
        // Điều kiện lọc theo công tắc tổng
        Specification<AuditConfig> byEnabled = hasEnabled(filter.getEnabled());
        // Kết hợp AND các điều kiện lại với nhau
        return byKeyword.and(byEnabled);
    }
}
