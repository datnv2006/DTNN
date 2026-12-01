package com.fis.bpm.start.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Map;

/**
 * Request payload for {@code POST /bpm/start/variables} — đặt biến lên instance đang chạy
 * ({@code RuntimeService.setVariables}). Biến sống theo instance, mất khi instance kết thúc.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VariablesRequest {

    /** Instance đang chạy. */
    private String processInstanceId;

    /** Biến cần đặt (ghi đè biến cùng tên). */
    private Map<String, Object> variables;
}
