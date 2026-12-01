package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kỳ của một tên hàng: các Năm có dữ liệu + năm hiện tại (giảm dần), và kỳ mới nhất có dữ liệu (null khi chưa có —
 * FE dùng tháng/năm hiện tại).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyPeriodsDto {

    private List<Integer> years;
    private Integer latestYear;
    private Integer latestMonth;
}
