package com.fis.inventory.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record StockMovementDto(Long id, Long warehouseId, Long goodsId, String goodsCategoryName,
        String goodsCode, String goodsName, String siteName, String buildingName, String compartmentName,
        String lotName, BigDecimal quantity, String uom, String movementType, LocalDate movementDate,
        Long voucherId, String voucherNo, Long orderId, Long decisionId,
        /** Tên ĐVT (AP_DOMAIN UNIT); {@code uom} là mã. */
        String uomName) {
}
