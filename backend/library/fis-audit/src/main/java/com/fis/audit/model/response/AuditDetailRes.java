package com.fis.audit.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Response chi tiết một hành động thay đổi (modal Diff) - màn S11.
 * Gồm thông tin mức bảng (từ table_log) + danh sách diff từng cột (từ column_log).
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuditDetailRes {

    // Id table_log
    private String tableLogId;

    // Gom nhóm theo hành động (= audit_log.id)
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

    // Danh sách diff từng cột (cũ -> mới)
    private List<ColumnDiffRes> columns;
}
