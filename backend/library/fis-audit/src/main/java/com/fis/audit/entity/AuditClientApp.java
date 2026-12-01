package com.fis.audit.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Ứng dụng được phép đẩy vết thay đổi dữ liệu vào topic {@code dtnn.audit.entity-change}.
 *
 * <p>Mỗi hệ thống / phân hệ bên ngoài một dòng; mọi service nội bộ DTNN dùng chung một mã
 * ({@code audit.app-code}, mặc định {@code FPT}). Consumer CHẶN bản tin có {@code appCode} thiếu,
 * không có ở đây, hoặc đang {@code STATUS=0} — chuyển sang DLQ.</p>
 *
 * <p>Bảng khai ở {@code Document/database/_gen_ddl.py} (khác {@link AuditConfig} vẫn nằm ngoài tài
 * liệu thiết kế CSDL).</p>
 *
 * @since 16/10/2026
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "AUDIT_CLIENT_APP")
@AllArgsConstructor
@NoArgsConstructor
public class AuditClientApp {

    /** STATUS: đang dùng. */
    public static final int STATUS_ACTIVE = 1;
    /** STATUS: ngừng (xoá mềm) — bản tin của app bị chuyển DLQ. */
    public static final int STATUS_INACTIVE = 0;

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_AUDIT_CLIENT_APP")
    @SequenceGenerator(sequenceName = "SEQ_AUDIT_CLIENT_APP", name = "SEQ_AUDIT_CLIENT_APP", allocationSize = 1)
    @Column(name = "AUDIT_CLIENT_APP_ID")
    private Long id;

    /** Mã app, duy nhất toàn bảng (kể cả dòng đã ngừng), không sửa sau khi tạo. */
    @Column(name = "APP_CODE", length = 50, nullable = false)
    private String appCode;

    @Column(name = "APP_NAME", length = 200, nullable = false)
    private String appName;

    /** Đơn vị / đầu mối phụ trách, ghi chú tích hợp. */
    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    /** 1 = đang dùng, 0 = ngừng. */
    @Column(name = "STATUS", length = 1)
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
