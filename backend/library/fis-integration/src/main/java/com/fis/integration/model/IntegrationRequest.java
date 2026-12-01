package com.fis.integration.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Yêu cầu gọi tích hợp: dữ liệu đầu vào (field của mình) + khóa idempotent tùy chọn.
 *
 * @author system
 * @since 2026-07-16
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IntegrationRequest {

    /** Field của mình, được template tham chiếu qua {@code ${input.x}}. */
    private Map<String, Object> input;

    /** Khóa chống trùng (tùy chọn); chỉ có tác dụng khi endpoint bật idempotency. */
    private String idempotencyKey;
}
