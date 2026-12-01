package com.fis.bpm.start.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for {@code POST /bpm/start/end-by-business-key} — kết thúc mọi instance đang
 * chạy của một businessKey mà KHÔNG đi qua user task (vd chứng từ được duyệt ngoài hệ thống).
 *
 * @author system
 * @since 2026-10-01
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndRequest {

    /**
     * Business key, convention {@code {entityType}:{entityId}} (bắt buộc).
     */
    private String businessKey;

    /**
     * Lý do kết thúc — lưu vào {@code ACT_HI_PROCINST.DELETE_REASON_} để tra lịch sử (bắt buộc).
     */
    private String reason;

    /**
     * Tuỳ chọn. Khi businessKey CHƯA có instance nào đang chạy: có processKey thì start bản mới nhất
     * rồi kết thúc ngay (để lịch sử Flowable vẫn có dấu vết); để trống thì không làm gì.
     */
    private String processKey;

    /**
     * Biến seed cho instance khi phải start (nullable) — chỉ dùng cùng {@link #processKey}.
     */
    private Map<String, Object> variables;
}
