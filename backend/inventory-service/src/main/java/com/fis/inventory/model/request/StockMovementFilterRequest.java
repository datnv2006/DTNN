package com.fis.inventory.model.request;

import lombok.Data;
import java.time.LocalDate;

/** Read-only lookup; warehouseId matches the selected node and its descendants. */
@Data
public class StockMovementFilterRequest {
    private Long movementId;
    private String keyword;
    private Long warehouseId;
    private Long goodsCategoryId;
    private Long goodsId;
    private String movementType;
    private LocalDate fromDate;
    private LocalDate toDate;
}
