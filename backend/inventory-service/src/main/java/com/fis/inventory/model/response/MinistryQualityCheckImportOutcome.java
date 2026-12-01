package com.fis.inventory.model.response;

import com.fis.inventory.dto.MinistryQualityCheckImportResultDto;

/** Internal result that carries the optional workbook separately from the JSON summary. */
public record MinistryQualityCheckImportOutcome(
        MinistryQualityCheckImportResultDto result,
        byte[] errorWorkbook) {
}
