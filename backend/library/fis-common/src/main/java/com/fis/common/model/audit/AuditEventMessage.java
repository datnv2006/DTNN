package com.fis.common.model.audit;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Contract JSON của một sự kiện thay đổi entity, gửi qua Kafka từ service nghiệp vụ sang consumer
 * ghi audit log.
 *
 * <p><b>Đây là contract liên hệ thống</b>, không phải DTO nội bộ: đặt ở {@code fis-common} vì cả
 * producer (Hibernate event listener của {@code fis-audit} ở mọi service nghiệp vụ) lẫn consumer
 * ({@code fis-audit} chạy trong log-service) đều nhìn thấy module này qua {@code fis-core}. Về sau khi đổi sang hệ thống log tập trung, bên
 * nhận chỉ cần parse đúng JSON này mà không cần biết class Java - vì vậy producer cấu hình
 * {@code add-type-info-headers: false}.</p>
 *
 * <p>Thêm field mới thì giữ nguyên {@link #schemaVersion}; đổi tên/xóa field thì phải tăng version
 * và thông báo cho mọi consumer.</p>
 *
 * @since 11/08/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class AuditEventMessage {

    /**
     * Phiên bản schema hiện tại của contract này.
     * <ul>
     *   <li>1 — {@code listField[].fieldName} là tên thuộc tính JPA.</li>
     *   <li>2 (29/09/2026) — {@code fieldName} là tên cột DB, {@code tableName} là tên bảng vật lý, đều HOA.</li>
     * </ul>
     */
    public static final int CURRENT_SCHEMA_VERSION = 2;

    /** INSERT. */
    public static final String ACTION_INSERT = "INSERT";
    /** UPDATE. */
    public static final String ACTION_UPDATE = "UPDATE";
    /** DELETE. */
    public static final String ACTION_DELETE = "DELETE";

    /**
     * Định danh duy nhất của sự kiện (UUID), sinh ở producer.
     *
     * <p>Consumer dùng làm khóa chính khi ghi Mongo để chống trùng: Kafka đảm bảo at-least-once nên
     * cùng một message có thể về lại sau khi consumer restart.</p>
     */
    private String eventId;

    /** Phiên bản schema của bản tin - xem {@link #CURRENT_SCHEMA_VERSION}. */
    private Integer schemaVersion;

    /**
     * Mã ứng dụng phát sự kiện — phải có trong bảng Oracle {@code AUDIT_CLIENT_APP} với
     * {@code STATUS = 1}; thiếu / lạ / đang ngừng thì consumer chuyển bản tin sang DLQ.
     * Mọi service nội bộ DTNN dùng chung một mã ({@code audit.app-code}, mặc định {@code FPT}).
     * Thêm 16/10/2026 — vẫn {@code schemaVersion} 2 vì chỉ THÊM trường.
     */
    private String appCode;

    /** Service phát sự kiện (lấy từ {@code spring.application.name}). */
    private String serviceName;

    /** Thời điểm thay đổi xảy ra. */
    private LocalDateTime actionDatetime;

    /** Người thực hiện (username / email / subject của token). */
    private String userId;

    /** IP client (ưu tiên X-Forwarded-For). */
    private String ipAddress;

    /** Đường dẫn API gây ra thay đổi; null nếu chạy ngoài request (batch, scheduler). */
    private String uriPath;

    /** INSERT | UPDATE | DELETE. */
    private String action;

    /** Khóa chính của bản ghi bị tác động. */
    private String rowid;

    /** Tên bảng DB vật lý, viết HOA (vd {@code AP_DOMAIN}). */
    private String tableName;

    /** Danh sách cột thay đổi (UPDATE: chỉ cột thực sự đổi). */
    private List<AuditFieldChange> listField;

    /**
     * Khóa Kafka của bản tin: {@code tableName#rowid}.
     *
     * <p>Mọi thay đổi của cùng một dòng dữ liệu phải vào cùng partition, nếu không thứ tự
     * cũ→mới trong {@code column_log} có thể bị đảo.</p>
     *
     * @return khóa partition
     */
    public String partitionKey() {
        return tableName + "#" + rowid;
    }
}
