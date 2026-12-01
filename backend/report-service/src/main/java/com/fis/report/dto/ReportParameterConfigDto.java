package com.fis.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Cấu hình 1 tham số của nguồn API (refresh-by).
 * type: 1 = giá trị cố định (value = hằng), 0 = map tới tham số khác (value = hiddenName tham số cha).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReportParameterConfigDto {
    private Long reportParameterConfigId;
    private String code;
    private Integer type;
    private String value;
}
