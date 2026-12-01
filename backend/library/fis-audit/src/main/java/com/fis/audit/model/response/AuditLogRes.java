package com.fis.audit.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response một dòng lịch sử thay đổi dữ liệu (mức bảng) cho bảng danh sách S11.
 * Dựng từ {@link com.fis.audit.document.TableLog}; {@code moduleLogId} = {@code audit_log.id}
 * dùng để drill xuống chi tiết diff.
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuditLogRes {

    // Id table_log (khóa dòng danh sách)
    private String id;

    // Gom nhóm theo hành động (= audit_log.id); dùng để lấy chi tiết diff
    private String moduleLogId;

    // Mã ứng dụng phát sự kiện (AUDIT_CLIENT_APP.APP_CODE); null = bản ghi chưa có trường này
    private String appCode;

    // Tên bảng/entity
    private String tableName;

    // Id bản ghi bị thay đổi
    private String rowId;

    // Action: INSERT/UPDATE/DELETE
    private String actionType;

    // Người thực hiện
    private String userId;

    // Thời điểm thao tác
    private LocalDateTime actionDate;
}
