package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Kết quả tổng hợp nhập danh sách kiểm tra chất lượng Bộ/ngành. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryQualityCheckImportResultDto {

    private int imported;
    private int total;
    private int errorCount;
    private String message;
}
