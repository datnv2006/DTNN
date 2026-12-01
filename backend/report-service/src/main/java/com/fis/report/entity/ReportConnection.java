package com.fis.report.entity;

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

import java.time.LocalDateTime;
import lombok.Setter;

/**
 * Kết nối CSDL nguồn (multi-DB động). Giữ cấu trúc bảng REPORT_CONNECTION của bộ tham khảo.
 * Password lưu dạng đã mã hóa ({@code v2:} AES-256-GCM, xem {@code PasswordEncrypter}).
 */
@Getter
@Setter
@Entity
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Table(name = "REPORT_CONNECTION")
public class ReportConnection {

    @Id
    @Column(name = "REPORT_CONNECTION_ID")
    @SequenceGenerator(name = "SEQ_REPORT_CONNECTION", sequenceName = "SEQ_REPORT_CONNECTION", allocationSize = 1)
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_REPORT_CONNECTION")
    private Long reportConnectionId;

    @Column(name = "CODE", length = 50)
    private String code;

    @Column(name = "NAME", length = 250)
    private String name;

    @Column(name = "URL", length = 500)
    private String url;

    @Column(name = "DRIVER", length = 100)
    private String driver;

    @Column(name = "USERNAME", length = 50)
    private String username;

    /**
     * Mật khẩu đã mã hoá bằng {@code PasswordEncrypter}: {@code v2:} + AES-256-GCM.
     * Bản v2 dài hơn bản mã DESede cũ (bản rõ 71 byte ra ~143 ký tự) nên cột phải là VARCHAR2(500) trên DB.
     */
    @Column(name = "PASSWORD", length = 500)
    private String password;

    /** 1 = hoạt động, 0 = ngừng. */
    @Column(name = "STATUS")
    private Integer status;

    /** Cấu hình pool dạng nhiều dòng "key==value". */
    @Column(name = "PROPERTIES", length = 500)
    private String properties;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    @Column(name = "CREATED_BY", length = 100, updatable = false)
    private String createdBy;

    @Column(name = "CREATED_AT", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
