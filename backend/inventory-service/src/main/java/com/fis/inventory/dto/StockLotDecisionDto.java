package com.fis.inventory.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Số quyết định nhập kho của Lô — nguồn "Lấy dữ liệu ngoài" của Biên bản lấy mẫu (điểm kết nối
 * {@code API_LOT_IMPORT_DECISION_LOOKUP}): {@code JSON_PATH} {@code $.data.decisionNo} gợi ý ô Số quyết định. Lô chưa có
 * Biên bản nhập đầy kho / biên bản không ghi Số quyết định ⇒ object rỗng (FE giữ nguyên ô).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StockLotDecisionDto {

    /** Số quyết định nhập kho ghi trên Biên bản nhập đầy kho mới nhất của Lô. */
    private String decisionNo;
}
