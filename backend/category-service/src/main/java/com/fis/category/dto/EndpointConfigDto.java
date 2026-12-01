package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Điểm kết nối (ITG_ENDPOINT) — cửa duy nhất cho mọi dữ liệu động: nạp danh sách chọn (nội bộ),
 * lấy dữ liệu điền form (bên thứ 3), gửi đi (QLVB).
 *
 * <p>Bản khai KHÔNG bao giờ chứa câu SQL: câu lệnh của nguồn kiểu SQL nằm ở
 * {@code REPORT_API.CONTENTS}, chỗ này chỉ giữ địa chỉ dịch vụ.
 *
 * @author system
 * @since 2026-09-23
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndpointConfigDto {

    private Long id;
    private String code;
    private String name;
    /** INTERNAL_LOOKUP · EXTERNAL_LOOKUP · EXTERNAL_SEND · EXTERNAL_SYNC. */
    private String endpointType;

    private String baseUrl;
    private String path;
    private String httpMethod;
    private String contentType;
    private String filePartName;

    private String headerTemplate;
    private String requestTemplate;
    private String responseExtract;
    private String resultCheck;

    private String authType;
    private String authUsername;
    private String apiKeyHeader;
    /**
     * Bí mật đã mã hóa. CHỈ nhận khi ghi — {@code getById}/{@code search} luôn trả null, vì trả về
     * là phát tán bí mật cho mọi người mở được màn danh mục. Không gửi field này khi cập nhật thì
     * giá trị cũ được giữ nguyên.
     */
    private String credentialEnc;

    private Integer retry;
    private Integer signingEnabled;
    private Integer idempotencyEnabled;
    private Integer cacheTtlSec;

    /** Cặp trường dựng dropdown khi điểm này nạp danh sách chọn. */
    private String valueField;
    private String labelField;

    /** 1 = hoạt động, 0 = ngừng. */
    private Integer active;

    /**
     * Số chỗ đang trỏ vào điểm này (cột "Dùng ở"). Chỉ ĐỌC — tính lúc tìm kiếm, client gửi lên
     * thì bị bỏ qua. Chi tiết từng chỗ lấy ở {@code GET /endpoint-config/{id}/used-by}.
     */
    private Long usedByCount;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
