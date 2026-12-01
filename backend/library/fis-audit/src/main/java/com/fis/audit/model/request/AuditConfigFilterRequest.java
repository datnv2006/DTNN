package com.fis.audit.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Filter request cho tìm kiếm cấu hình audit (AUDIT_CONFIG) - màn S11.
 * Chỉ chứa điều kiện lọc; phân trang/sắp xếp dùng SearchRequest wrapper ở controller.
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditConfigFilterRequest {

    // Từ khóa lọc theo entityName HOẶC tableName (không phân biệt hoa thường)
    private String keyword;

    // Trạng thái công tắc tổng: 'Y' = bật, 'N' = tắt (tùy chọn)
    private String enabled;
}
