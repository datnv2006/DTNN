package com.fis.integration.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * DTO CRUD cấu hình endpoint.
 *
 * @author system
 * @since 2026-07-16
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndpointDto {

    private Long id;
    private String code;
    private String name;
    private String baseUrl;
    private String path;
    private String httpMethod;
    private String contentType;
    private String headerTemplate;
    private String requestTemplate;
    private String responseExtract;
    private String resultCheck;
    private String authType;
    private String authUsername;
    private String apiKeyHeader;
    private String credentialEnc;
    private Integer retry;
    private Integer signingEnabled;
    private Integer idempotencyEnabled;
    private Integer active;

    // 5 trường entity bổ sung 23/09 nhưng DTO thiếu -> POST /integration/endpoints ghi ENDPOINT_TYPE NULL
    // (ORA-01400, cột NOT NULL). Thêm 14/10/2026.
    /** INTERNAL_LOOKUP · EXTERNAL_LOOKUP · EXTERNAL_SEND (bỏ trống khi tạo = EXTERNAL_SEND). */
    private String endpointType;
    private String filePartName;
    private Integer cacheTtlSec;
    private String valueField;
    private String labelField;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
