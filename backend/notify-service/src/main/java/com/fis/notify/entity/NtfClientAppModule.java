package com.fis.notify.entity;

import java.time.LocalDateTime;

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

/**
 * Phân hệ mà một {@link NtfClientApp} nhận thông báo. Bảng con vì trường là multiselect.
 *
 * <p>Không FK cứng tới {@code NTF_CLIENT_APP} (chỉ index) — cùng quy ước các danh mục mềm của
 * service; bên ghi ({@code NtfClientAppServiceImpl}) tự giữ toàn vẹn.
 *
 * @since 2026-10-13
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "NTF_CLIENT_APP_MODULE")
@AllArgsConstructor
@NoArgsConstructor
public class NtfClientAppModule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_NTF_CLIENT_APP_MODULE")
    @SequenceGenerator(sequenceName = "SEQ_NTF_CLIENT_APP_MODULE", name = "SEQ_NTF_CLIENT_APP_MODULE",
            allocationSize = 1)
    @Column(name = "NTF_CLIENT_APP_MODULE_ID")
    private Long id;

    @Column(name = "NTF_CLIENT_APP_ID", nullable = false)
    private Long clientAppId;

    /** AP_DOMAIN TYPE='NOTIFY_MODULE'. */
    @Column(name = "MODULE_CODE", length = 50, nullable = false)
    private String moduleCode;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
