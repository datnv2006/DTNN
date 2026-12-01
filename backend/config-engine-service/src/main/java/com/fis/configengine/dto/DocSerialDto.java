package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một serial còn trong kho để chọn ở Xuất hàng theo serial. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocSerialDto {

    private String serialNo;
    private String goodsCode;
    private String goodsName;
    /** Số chứng từ đã dùng serial này ở phiếu khác; {@code null} = còn chọn được. */
    private String usedBy;
}
