package com.fis.inventory.dto;

public record StockMovementDocumentDto(Long id, String docTypeCode, String docTypeName,
        String docNo, String docDate, String creator) {
}
