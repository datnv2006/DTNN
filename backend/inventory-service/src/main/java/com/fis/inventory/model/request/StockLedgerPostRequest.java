package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Yêu cầu ghi một phiếu nhập/xuất vào sổ kho (STOCK_MOVEMENT APPROVED). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StockLedgerPostRequest {

    /** IMPORT, EXPORT hoặc OPENING (tồn kho ban đầu của Bộ/Ngành). */
    private String movementType;
    private Long warehouseId;
    private Long goodsId;
    private String method;
    private String qualityGrade;
    private Long voucherId;
    private Long orderId;
    private Long decisionId;
    private LocalDateTime movementDate;
    private String description;
    private String user;
    /**
     * Tuỳ chọn: khi sửa, ghi lại lên CHÍNH dòng STOCK_MOVEMENT này (giữ MOVEMENT_ID, CREATED_AT, CREATED_BY) —
     * người gọi phải đã {@code reverse} dòng đó trước.
     */
    private Long movementId;
    private List<Line> lines;

    /** Một dòng chi tiết. Nhập: tạo lô tồn mới. Xuất: bắt buộc {@code stockInventoryDetailId} của lô bị trừ. */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long stockInventoryDetailId;
        private String serialNo;
        private BigDecimal qty;
        private BigDecimal unitPrice;
    }
}
