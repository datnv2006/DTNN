package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Một thẻ lô hàng (the-lo-hang.md §Phạm vi thẻ): Lương thực · Muối = 1 BB nhập đầy kho Đã duyệt (lô × Số QĐ); Vật tư = các
 * Phiếu nhập kho Đã duyệt của lô cùng Số QĐ (gom theo sổ kho {@code STOCK_MOVEMENT}).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LotCardDto {
    /** Khoá thẻ: {@code B-<id BB nhập đầy kho>} hoặc {@code V-<lô>-<id QĐ>-<mặt hàng>} — dùng lại khi In thẻ. */
    private String key;
    private boolean equipment;
    /** Nút kho của thẻ (Lô, hoặc Ngăn khi biên bản bỏ trống Lô). */
    private Long warehouseId;
    private String warehouseCode;
    private String branchName;
    private String siteName;
    private String buildingName;
    private String compartmentName;
    private String lotName;
    private Long goodsId;
    private String goodsName;
    /** Mô tả quy cách của mặt hàng ({@code GOODS.DESCRIPTION}; trống thì tên hàng) — dòng "Loại …" trên thẻ. */
    private String goodsSpec;
    private String decisionNo;
    /** Số BB nhập đầy kho của thẻ (Lương thực · Muối). */
    private String sourceDocNo;
    /** Lương thực · Muối: Khối lượng (1000 kg) theo BB nhập đầy kho; Vật tư: tổng Số lượng thực nhập của các PNK. */
    private BigDecimal qty;
    /** Tổng sổ kho (PNK Đã duyệt) của lô × Số QĐ — đối chiếu với {@code qty}. */
    private BigDecimal ledgerQty;
    private BigDecimal bagQty;
    private String uom;
    private LocalDate startDate;
    private LocalDate endDate;
    private String storageMethod;
    private String keeperName;
    private Integer serialCount;
    /** Chỉ có ở In thẻ: ảnh PNG mã QR dạng data URI. */
    private String qrImage;
}
