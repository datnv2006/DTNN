package com.fis.bpm.client.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload cho {@code POST /bpm/start/end-by-business-key}.
 * Mirrors bpm-service {@code com.fis.bpm.start.model.EndRequest}.
 *
 * @author system
 * @since 2026-10-01
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkflowEndRequest {

    /** Business key, convention {@code {entityType}:{entityId}}. */
    private String businessKey;

    /** Lý do kết thúc — lưu vào lịch sử Flowable. */
    private String reason;

    /** Tuỳ chọn: chưa có instance đang chạy thì start rồi kết thúc ngay. */
    private String processKey;

    /** Biến seed khi phải start (nullable). */
    private Map<String, Object> variables;
}
