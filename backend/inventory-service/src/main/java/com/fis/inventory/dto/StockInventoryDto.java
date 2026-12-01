package com.fis.inventory.dto;

import java.math.BigDecimal;

/**
 * Một dòng tồn kho = một mặt hàng tại một nút kho (BR4). {@code totalQty = availableQty + holdQty} (BR1).
 *
 * @param manageSerial hàng quản lý theo serial ({@code GOODS.MANAGE_SERIAL}, BA chốt 12/10) — mở được vùng F
 */
public record StockInventoryDto(Long id, Long warehouseId, Long goodsId, String goodsCategoryName, String goodsCode,
        String goodsName, String branchName, String siteName, String buildingName, String compartmentName,
        String lotName, BigDecimal totalQty, BigDecimal availableQty, BigDecimal holdQty, String uom,
        boolean manageSerial) {
}
