package com.fis.audit.document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;

/**
 * Bản ghi audit thô (AUDIT_LOG). Lưu MongoDB.
 *
 * <p>Cột theo schema: AUDIT_LOG_ID, AUDIT_DATETIME, AUDIT_CONTENT (JSON), SYNC_STATUS, QUERY_ROWID.</p>
 *
 * <p>Từ 11/08/2026 bản ghi được tạo bởi consumer Kafka
 * ({@code com.fis.audit.listener.AuditEventKafkaListener}) và bung ra
 * {@code table_log}/{@code column_log} ngay trong cùng lượt xử lý, nên {@code syncStatus} luôn là
 * {@link #SYNC_DONE}. Trường này giữ lại để tương thích schema cũ và để đánh dấu nếu sau này có
 * bản ghi nạp tay chưa bung.</p>
 *
 * <p>{@code _id} chính là {@code eventId} do producer sinh — đây là chốt chặn chống trùng khi Kafka
 * giao lại message (at-least-once).</p>
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "audit_log")
@CompoundIndex(name = "ix_audit_sync_time", def = "{'syncStatus': 1, 'auditDatetime': 1}")
public class AuditLog {

    /** SYNC_STATUS: chưa đồng bộ. */
    public static final int SYNC_NEW = 0;
    /** SYNC_STATUS: đã bung ra table_log/column_log. */
    public static final int SYNC_DONE = 1;

    /** AUDIT_LOG_ID — dùng luôn eventId của bản tin Kafka để chống trùng. */
    @Id
    private String id;

    /** AUDIT_DATETIME. */
    private LocalDateTime auditDatetime;

    /** AUDIT_CONTENT — chuỗi JSON gốc nhận từ Kafka (giữ nguyên bản thô để đối chiếu/replay). */
    private String auditContent;

    /** SYNC_STATUS — 0 = mới, 1 = đã bung ra table_log/column_log. */
    private Integer syncStatus;

    /** QUERY_ROWID — định vị bản ghi (tableName#rowid), trùng với khóa partition Kafka. */
    private String queryRowid;
}
