package com.fis.audit.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.ZoneId;
import java.time.LocalDateTime;

/**
 * Cấu hình bật/tắt ghi audit theo entity/bảng (Oracle). Danh sách bật được nạp vào Redis
 * (xem {@code com.fis.audit.service.AuditToggleService}).
 *
 * @since 30/06/2026
 */
@Getter
@Setter
@Builder
@Entity
@NoArgsConstructor
@AllArgsConstructor
@Table(name = "AUDIT_CONFIG")
public class AuditConfig {

    public static final String YES = "Y";
    public static final String NO = "N";

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "AUDIT_CONFIG_SEQ")
    @SequenceGenerator(
            name = "AUDIT_CONFIG_SEQ",
            sequenceName = "AUDIT_CONFIG_SEQ",
            allocationSize = 1
    )
    @Column(name = "ID")
    private Long id;

    /** Tên JPA entity (simpleName) - khớp kiểm tra ở event listener. */
    @Column(name = "ENTITY_NAME", nullable = false, unique = true)
    private String entityName;

    /** Tên bảng DB - hiển thị cho admin. */
    @Column(name = "TABLE_NAME")
    private String tableName;

    /** Công tắc tổng theo bảng: Y/N. */
    @Column(name = "ENABLED", nullable = false)
    private String enabled;

    @Column(name = "LOG_INSERT", nullable = false)
    private String logInsert;

    @Column(name = "LOG_UPDATE", nullable = false)
    private String logUpdate;

    @Column(name = "LOG_DELETE", nullable = false)
    private String logDelete;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @PrePersist
    protected void onPrePersist() {
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        if (createdAt == null) {
            createdAt = now;
        }
        if (enabled == null) {
            enabled = YES;
        }
        if (logInsert == null) {
            logInsert = YES;
        }
        if (logUpdate == null) {
            logUpdate = YES;
        }
        if (logDelete == null) {
            logDelete = YES;
        }
    }

    @PreUpdate
    protected void onPreUpdate() {
        updatedAt = LocalDateTime.now(ZoneId.systemDefault());
    }
}
