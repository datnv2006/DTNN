package com.fis.audit.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * TABLE_LOG — 1 bản ghi cho mỗi (bảng, dòng) bị thay đổi, bung ra từ {@link AuditLog}. Lưu MongoDB.
 *
 * <p>Cột: TABLE_LOG_ID, MODULE_LOG_ID, TABLE_NAME, ROW_ID, ACTION_TYPE, USER_ID, ACTION_DATE.
 * Đây là collection màn tra cứu lịch sử thay đổi (S11) đọc trực tiếp — <b>đổi tên field ở đây phải
 * sửa cả</b> {@code AuditLogQueryServiceImpl} (cùng library).</p>
 *
 * <p>Index (thêm 16/10/2026 — trước đó chỉ có {@code _id} + {@code moduleLogId} nên màn tra cứu sắp
 * theo {@code actionDate} phải quét cả collection): {@code actionDate} giảm dần cho trang mặc định,
 * {@code (appCode, actionDate)} cho lọc theo ứng dụng, {@code (tableName, rowId)} cho tra lịch sử
 * một dòng dữ liệu. Tạo tự động vì log-service bật {@code spring.data.mongodb.auto-index-creation}.</p>
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "table_log")
@CompoundIndex(name = "ix_table_log_action_date", def = "{'actionDate': -1}")
@CompoundIndex(name = "ix_table_log_app_date", def = "{'appCode': 1, 'actionDate': -1}")
@CompoundIndex(name = "ix_table_log_table_row", def = "{'tableName': 1, 'rowId': 1}")
public class TableLog {

    /** TABLE_LOG_ID. */
    @Id
    private String id;

    /** MODULE_LOG_ID — gom các table_log cùng một hành động (= audit_log.id = eventId). */
    @Indexed
    private String moduleLogId;

    /**
     * APP_CODE — ứng dụng phát sự kiện ({@code AUDIT_CLIENT_APP}), viết HOA. Thêm 16/10/2026; bản ghi
     * cũ được {@code AuditAppCodeBackfill} gán mã nội bộ lúc log-service khởi động.
     */
    private String appCode;

    /** TABLE_NAME. */
    private String tableName;

    /** ROW_ID — khóa chính bản ghi. */
    private String rowId;

    /** ACTION_TYPE — INSERT/UPDATE/DELETE. */
    private String actionType;

    /** USER_ID. */
    private String userId;

    /** ACTION_DATE. */
    private LocalDateTime actionDate;
}
