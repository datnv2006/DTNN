package com.fis.inventory.dto;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một DÒNG HÀNG của quyết định nhập cho ô "Số quyết định nhập" trang bìa sổ (So-bao-quan.md 06/10, 12/10).
 * QĐ nhiều dòng hàng thì mỗi dòng một lựa chọn — chọn xong tự điền Loại hàng + Tên hàng.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreservationDecisionGoodsDto {

    private String decisionNo;
    private LocalDate decisionDate;
    /** Trích yếu quyết định. */
    private String summary;
    private Long goodsCategoryId;
    private Long goodsId;
    private String goodsName;
}
