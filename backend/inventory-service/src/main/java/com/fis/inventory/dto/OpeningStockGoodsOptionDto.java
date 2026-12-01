package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một lựa chọn Tên hàng của màn Tồn kho ban đầu: {@code value} = GOODS_ID, {@code label} = tên hàng, {@code code} = mã
 * hàng, {@code uom} = Đơn vị tính ({@code GOODS.UOM}) để form tự điền khi chọn hàng.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class OpeningStockGoodsOptionDto {
    private Long value;
    private String label;
    private String code;
    private String uom;
    /** Tên ĐVT (AP_DOMAIN UNIT) để hiển thị; chưa khai trong danh mục thì giữ nguyên mã. */
    private String uomName;
}
