package com.fis.audit.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Filter request cho tra cứu lịch sử thay đổi dữ liệu (collection table_log) - màn S11.
 * Chỉ chứa điều kiện lọc; phân trang/sắp xếp dùng SearchRequest wrapper ở controller.
 *
 * <p>Các bộ lọc (đều tùy chọn): entity/bảng, action, người thực hiện, khoảng thời gian, id bản ghi.</p>
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class AuditLogFilterRequest {

    // Mã ứng dụng phát sự kiện (AUDIT_CLIENT_APP.APP_CODE, khớp chính xác); rỗng = mọi ứng dụng
    private String appCode;

    // Tên bảng/entity (VD USER, APP_GROUP, FUNCTION); rỗng = mọi entity
    private String tableName;

    // Action: INSERT/UPDATE/DELETE; rỗng = tất cả
    private String action;

    // Người thực hiện (userId, không phân biệt hoa thường); rỗng = mọi người
    private String userId;

    // Id bản ghi bị thay đổi (rowId); rỗng = mọi bản ghi
    private String rowId;

    // Khoảng thời gian thao tác (ACTION_DATE): từ ngày / đến ngày (tùy chọn)
    private LocalDateTime fromDate;
    private LocalDateTime toDate;
}
