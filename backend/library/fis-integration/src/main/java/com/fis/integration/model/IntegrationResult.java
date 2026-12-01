package com.fis.integration.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Kết quả gọi tích hợp đã chuẩn hóa về field của mình.
 *
 * @author system
 * @since 2026-07-16
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class IntegrationResult {

    /** true nếu gọi + kiểm tra nghiệp vụ thành công. */
    private boolean success;

    /** Dữ liệu đã trích + ánh xạ về field của mình. */
    private Map<String, Object> data;

    /** Response thô của bên thứ 3 (để đối soát/log). */
    private String rawResponse;

    /** true nếu trả từ kết quả đã cache (gọi trùng idempotencyKey). */
    private boolean duplicate;

    private String errorCode;
    private String errorMessage;

    public static IntegrationResult ok(Map<String, Object> data, String rawResponse) {
        return IntegrationResult.builder()
                .success(true)
                .data(data)
                .rawResponse(rawResponse)
                .build();
    }

    public static IntegrationResult fail(String errorCode, String errorMessage) {
        return IntegrationResult.builder()
                .success(false)
                .errorCode(errorCode)
                .errorMessage(errorMessage)
                .build();
    }
}
