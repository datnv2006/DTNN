package com.fis.inventory.service.impl;

import com.fis.inventory.service.StockLedgerService;

/**
 * Chiều của bản ghi Bộ/Ngành: Nhập hoặc Xuất. Hai màn dùng chung luật (md Bo_nganh/2: "giống hệt màn Nhập"), chỉ khác
 * nhãn Ngày nhập/Ngày xuất, Loại nhập/Loại xuất và tên trường trong request.
 */
enum MinistryDirection {

    IMPORT(StockLedgerService.IMPORT, "ministryImport", "MINISTRY_IMPORT", "importDate", "note"),
    EXPORT(StockLedgerService.EXPORT, "ministryExport", "MINISTRY_EXPORT", "movementDate", "description");

    /** Giá trị STOCK_MOVEMENT.MOVEMENT_TYPE. */
    final String ledgerType;
    /** Tiền tố khóa message riêng của chiều này (nhãn, thông báo khóa M, không tìm thấy). */
    final String messagePrefix;
    /** DOCUMENT_LINK.OBJECT_TYPE của File đính kèm. */
    final String attachmentType;
    /** Tên trường ngày / ghi chú trong request — dùng làm {@code field} của errors[]. */
    final String dateField;
    final String noteField;

    MinistryDirection(String ledgerType, String messagePrefix, String attachmentType, String dateField,
                      String noteField) {
        this.ledgerType = ledgerType;
        this.messagePrefix = messagePrefix;
        this.attachmentType = attachmentType;
        this.dateField = dateField;
        this.noteField = noteField;
    }

    /** Hướng của danh mục Loại nhập/xuất ({@code MinistryCatalogService#getMethods}). */
    String methodDirection() {
        return name();
    }

    boolean isImport() {
        return this == IMPORT;
    }
}
