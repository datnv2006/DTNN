package com.fis.notify.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO của {@code NTF_CLIENT_APP} + phân hệ ({@code NTF_CLIENT_APP_MODULE}).
 *
 * <p><b>Credential Firebase chỉ đi MỘT chiều vào.</b> {@link #credentialJson} là write-only
 * ({@code WRITE_ONLY}: không bao giờ có trong response, kể cả đã mã hoá); ra ngoài chỉ có
 * {@link #fcmProjectId} và {@link #hasCredential}. Server bỏ qua {@code fcmProjectId}/{@code hasCredential}
 * client gửi lên — chúng suy từ credential.
 *
 * @since 2026-10-13
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NtfClientAppDto {

    private Long id;
    private String appCode;
    private String appName;
    private String channelCode;
    private String baseUrl;
    private List<String> moduleCodes;

    /** Chỉ đọc: lấy từ {@code project_id} trong file credential. */
    private String fcmProjectId;

    /** Chỉ đọc: app đã có credential hay chưa. */
    private boolean hasCredential;

    /**
     * Chỉ ghi: NỘI DUNG file JSON service account (chuỗi). {@code null}/rỗng khi sửa = giữ credential
     * hiện có.
     */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String credentialJson;

    /** Chỉ ghi: {@code true} khi sửa = xoá credential hiện có. */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private Boolean clearCredential;

    private Integer status;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
