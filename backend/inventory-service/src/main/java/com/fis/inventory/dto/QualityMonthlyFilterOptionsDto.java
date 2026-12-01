package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/** Giá trị có trong dữ liệu của tên hàng — nguồn 3 combobox của Lọc nâng cao: Chi cục, Điểm kho, Tên hàng. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyFilterOptionsDto {

    private List<String> branches;
    private List<String> sites;
    private List<String> goodsNames;
}
