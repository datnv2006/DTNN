package com.fis.audit.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO ứng dụng được phép đẩy vết thay đổi dữ liệu (bảng AUDIT_CLIENT_APP).
 *
 * @since 16/10/2026
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class AuditClientAppDto {

    // Định danh
    private Long id;

    // Mã ứng dụng — bên phát truyền ở AuditEventMessage.appCode; không sửa sau khi tạo
    private String appCode;

    // Tên hiển thị trên màn tra cứu
    private String appName;

    // Đơn vị / đầu mối phụ trách
    private String description;

    // 1 = đang dùng, 0 = ngừng
    private Integer status;

    // Thông tin ghi vết (audit)
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
