package com.fis.bpm.start.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả {@code POST /bpm/start/end-by-business-key}.
 *
 * @author system
 * @since 2026-10-01
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndResult {

    /**
     * Id các instance đã kết thúc. Rỗng = businessKey không có instance nào và không được yêu cầu start.
     */
    private List<String> processInstanceIds;

    /**
     * {@code true} nếu instance được start mới chỉ để ghi dấu rồi kết thúc ngay
     * (businessKey chưa có instance đang chạy).
     */
    private boolean startedForRecord;
}
