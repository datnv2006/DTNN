package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocImportRowDefaultsTest {
    @Test
    void defaultsActualQuantityWithoutReplacingTheUsersActualCount() {
        var types = mock(DocTypeRepository.class);
        var fields = mock(DocTypeFieldRepository.class);
        when(types.findByCodeIgnoreCase("PNK")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(
                DocTypeField.builder().gridKey("GOODS").fieldKey("ACTUAL_QTY").defaultExpr("DOC_QTY").status(1).build(),
                DocTypeField.builder().gridKey("GOODS").fieldKey("AMOUNT").defaultExpr("ACTUAL_QTY * UNIT_PRICE").status(1).build()));
        var service = new DocAggregateDefaults(types, fields);
        var result = service.applyRowFormulas("PNK", Map.of("GOODS", List.of(
                Map.of("DOC_QTY", "10", "UNIT_PRICE", "20"),
                Map.of("DOC_QTY", "10", "ACTUAL_QTY", "9", "UNIT_PRICE", "20")))).get("GOODS");
        assertEquals("10", result.get(0).get("ACTUAL_QTY"));
        assertEquals("200", result.get(0).get("AMOUNT"));
        assertEquals("9", result.get(1).get("ACTUAL_QTY"));
        assertEquals("180", result.get(1).get("AMOUNT"));
    }
}
