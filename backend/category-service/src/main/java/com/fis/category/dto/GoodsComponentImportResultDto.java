package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/** Kết quả nhập file — all-or-nothing: có lỗi thì không ghi dòng nào. */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsComponentImportResultDto {

    private int totalRows;
    private int successRows;
    /** Tổng số dòng lỗi (có thể lớn hơn số lỗi trả về trong errors). */
    private int errorRows;
    /** Tối đa 20 lỗi đầu tiên. */
    @Builder.Default
    private List<String> errors = new ArrayList<>();
}
