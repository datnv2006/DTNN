package com.fis.audit.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Filter request tìm kiếm ứng dụng ghi vết (AUDIT_CLIENT_APP).
 * Chỉ chứa điều kiện lọc; phân trang/sắp xếp dùng SearchRequest wrapper ở controller.
 *
 * @since 16/10/2026
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditClientAppFilterRequest {

    // Từ khóa lọc theo appCode HOẶC appName (chứa, không phân biệt hoa thường)
    private String keyword;

    // 1 = đang dùng, 0 = ngừng; null = tất cả
    private Integer status;
}
