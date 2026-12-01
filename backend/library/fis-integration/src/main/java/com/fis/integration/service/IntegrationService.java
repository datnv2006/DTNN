package com.fis.integration.service;

import com.fis.integration.model.IntegrationRequest;
import com.fis.integration.model.IntegrationResult;

import java.util.Map;

/**
 * Điểm vào gọi API bên thứ 3 theo cấu hình động (map field mình ↔ field họ).
 *
 * @author system
 * @since 2026-07-16
 */
public interface IntegrationService {

    /**
     * Gọi endpoint theo mã với dữ liệu đầu vào.
     *
     * @param code  mã endpoint (ITG_ENDPOINT.CODE)
     * @param input field của mình (template tham chiếu qua ${input.x})
     * @return kết quả đã chuẩn hóa về field của mình
     */
    IntegrationResult execute(String code, Map<String, Object> input);

    /**
     * Gọi endpoint với request đầy đủ (kèm idempotencyKey).
     */
    IntegrationResult execute(String code, IntegrationRequest request);
}
