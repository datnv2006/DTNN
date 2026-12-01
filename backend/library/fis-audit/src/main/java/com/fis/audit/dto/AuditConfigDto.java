package com.fis.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO truyền dữ liệu cho cấu hình bật/tắt audit (bảng AUDIT_CONFIG) - màn S11.
 * Phản chiếu đầy đủ các trường của entity dùng chung {@link com.fis.audit.entity.AuditConfig}.
 *
 * @author system
 * @since 2026-07-01
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuditConfigDto {

    // Định danh cấu hình
    private Long id;

    // Tên JPA entity (khóa kỹ thuật, unique)
    private String entityName;

    // Tên bảng DB hiển thị cho admin
    private String tableName;

    // Công tắc tổng: 'Y' = bật, 'N' = tắt
    private String enabled;

    // Cờ theo action: 'Y'/'N'
    private String logInsert;
    private String logUpdate;
    private String logDelete;

    // Thông tin ghi vết (audit)
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
