package com.fis.bpm.client.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả {@code POST /bpm/start/end-by-business-key}.
 * Mirrors bpm-service {@code com.fis.bpm.start.model.EndResult}.
 *
 * @author system
 * @since 2026-10-01
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EndResultDto {

    /** Id các instance đã kết thúc; rỗng nếu không có gì để kết thúc. */
    private List<String> processInstanceIds;

    /** {@code true} nếu instance được start mới chỉ để ghi dấu rồi kết thúc ngay. */
    private boolean startedForRecord;
}
