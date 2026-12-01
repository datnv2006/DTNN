package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Bảng dữ liệu của một kỳ: KHÔNG phân trang (md: chân bảng "N Ngăn/lô"). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyListDto {

    private List<QualityMonthlyResultDto> rows;
    private int total;
}
