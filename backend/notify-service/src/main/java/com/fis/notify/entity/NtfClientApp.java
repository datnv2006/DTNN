package com.fis.notify.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Ứng dụng nhận thông báo — một web hoặc một app di động đi qua notify-service.
 *
 * <p>Tách bảng riêng vì nhiều app dùng chung một engine: mỗi app có domain/scheme riêng
 * ({@link #baseUrl}) và (với MOBILE) khoá Firebase riêng ({@link #fcmCredentialEnc}). Client chỉ
 * truyền {@link #appCode} khi đăng ký thiết bị, mọi thứ còn lại tra từ đây.
 *
 * <p>Phân hệ app phục vụ nằm ở {@link NtfClientAppModule} (một app nhiều phân hệ).
 *
 * @since 2026-10-13
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "NTF_CLIENT_APP")
@AllArgsConstructor
@NoArgsConstructor
public class NtfClientApp {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_NTF_CLIENT_APP")
    @SequenceGenerator(sequenceName = "SEQ_NTF_CLIENT_APP", name = "SEQ_NTF_CLIENT_APP", allocationSize = 1)
    @Column(name = "NTF_CLIENT_APP_ID")
    private Long id;

    /** Mã app, duy nhất toàn bảng (kể cả dòng đã ngừng) — client truyền đúng mã này khi đăng ký thiết bị. */
    @Column(name = "APP_CODE", length = 50, nullable = false)
    private String appCode;

    @Column(name = "APP_NAME", length = 200, nullable = false)
    private String appName;

    /** AP_DOMAIN TYPE='NOTIFY_CHANNEL': {@code WEB} hoặc {@code MOBILE}. */
    @Column(name = "CHANNEL_CODE", length = 20, nullable = false)
    private String channelCode;

    /**
     * WEB: {@code https://domain/subpath} (không có {@code /} cuối). MOBILE: {@code <scheme>://}.
     * Ghép trước đường dẫn tương đối của template. {@code NULL} (chỉ WEB) = giữ đường dẫn tương đối.
     */
    @Column(name = "BASE_URL", length = 500)
    private String baseUrl;

    /** Chỉ MOBILE. Tự lấy từ file credential — để người quản trị biết khoá thuộc project nào. */
    @Column(name = "FCM_PROJECT_ID", length = 100)
    private String fcmProjectId;

    /**
     * Chỉ MOBILE. File JSON service account đã MÃ HOÁ ({@code EncryptionUtils}, khoá
     * {@code MASTER_PASSWORD}). Không bao giờ ra khỏi service dạng rõ — API chỉ trả
     * {@code hasCredential}.
     */
    @Lob
    @Column(name = "FCM_CREDENTIAL_ENC")
    private String fcmCredentialEnc;

    /** 1 = đang dùng, 0 = ngừng (xoá mềm). */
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
