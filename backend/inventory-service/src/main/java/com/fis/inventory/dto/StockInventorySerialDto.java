package com.fis.inventory.dto;

import java.time.LocalDate;

/**
 * Một serial đang nằm trong kho (vùng F). {@code exportable=false} khi serial thuộc dòng {@code STOCK_MOVEMENT} đang
 * {@code MOVEMENT_STATUS='HOLD'}; {@code holdReason} = tên hình thức xuất ({@code METHOD}) của dòng giữ đó.
 */
public record StockInventorySerialDto(Long id, String serialNo, LocalDate warrantyStartDate, LocalDate warrantyEndDate,
        boolean exportable, String holdReason) {
}
