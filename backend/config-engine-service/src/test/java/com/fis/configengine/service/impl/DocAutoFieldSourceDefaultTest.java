package com.fis.configengine.service.impl;

import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DocAutoFieldSourceDefaultTest {
    private final DocTypeRepository types = mock(DocTypeRepository.class);
    private final DocTypeFieldRepository fields = mock(DocTypeFieldRepository.class);
    private final DocFieldKeyRepository keys = mock(DocFieldKeyRepository.class);
    private final DocFieldOptionService options = mock(DocFieldOptionService.class);
    private final DocTypeConfigService configs = mock(DocTypeConfigService.class);
    private final MessageHelper messages = mock(MessageHelper.class);
    private final DocAutoFieldVerifier verifier = new DocAutoFieldVerifier(types, fields, keys, options, configs, messages);

    private void schema() {
        when(types.findByCodeIgnoreCase("TEST")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(DocTypeField.builder()
                .fieldKey("USER_UNIT").widget("LABEL").sourceKind("SQL").dependsOn("FORM_MODE")
                .defaultExpr("SOURCE_VALUE()").status(1).build()));
    }

    @Test
    void editDoesNotRevalidateASnapshotAgainstTheCurrentLoginSource() {
        schema();
        assertDoesNotThrow(() -> verifier.verify("TEST", Map.of("FORM_MODE", "EDIT"), Map.of("USER_UNIT", "OLD"), null));
        verifyNoInteractions(options, configs);
    }

    @Test
    void createStillValidatesTheConfiguredSource() {
        schema();
        when(configs.fetch("TEST")).thenReturn(new DocTypeConfigDto());
        when(options.getOptions("TEST", "USER_UNIT", null, Map.of("FORM_MODE", "CREATE")))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("ACTUAL").build()));
        assertDoesNotThrow(() -> verifier.verify("TEST", Map.of("FORM_MODE", "CREATE"), Map.of("USER_UNIT", "ACTUAL"), null));
        when(messages.getMessage("businessMinutes.validation.autoField.mismatch", "USER_UNIT", "OTHER", "FORM_MODE"))
                .thenReturn("Value does not match source");
        var createContext = Map.of("FORM_MODE", "CREATE");
        var mismatchedAttrs = Map.of("USER_UNIT", "OTHER");
        assertThrows(ValidationException.class,
                () -> verifier.verify("TEST", createContext, mismatchedAttrs, null));
    }

    @Test
    void rootDecisionCanOmitAnOptionalParentButStillChecksTheQuantity() {
        schema();
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(DocTypeField.builder()
                .fieldKey("DOC_QTY").widget("LABEL").sourceKind("SQL")
                .dependsOn("DOC_NO,DECISION_NO?").status(1).build()));
        when(configs.fetch("TEST")).thenReturn(new DocTypeConfigDto());
        when(options.getOptions(eq("TEST"), eq("DOC_QTY"), isNull(), anyMap()))
                .thenAnswer(call -> {
                    Map<String, String> params = call.getArgument(3);
                    assertEquals("ROOT", params.get("DOC_NO"));
                    assertTrue(params.containsKey("DECISION_NO"));
                    assertNull(params.get("DECISION_NO"));
                    return List.of(DocFieldOptionDto.builder().value("10").build());
                });
        assertDoesNotThrow(() -> verifier.verify("TEST", Map.of("FORM_MODE", "CREATE"),
                Map.of("DOC_NO", "ROOT", "DOC_QTY", "10"), null));
        var createContext = Map.of("FORM_MODE", "CREATE");
        var wrongQuantity = Map.of("DOC_NO", "ROOT", "DOC_QTY", "99");
        assertThrows(ValidationException.class, () -> verifier.verify("TEST", createContext, wrongQuantity, null));
    }

    @Test
    void optionalContextStillUsesTheKnownDirectionAndProcess() {
        schema();
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(DocTypeField.builder()
                .fieldKey("WAREHOUSE_ID").widget("TREESELECT").sourceKind("SQL")
                .dependsOn("DIRECTION?,PROCESS_INSTANCE_ID?").status(1).build()));
        when(configs.fetch("TEST")).thenReturn(new DocTypeConfigDto());
        when(options.getOptions("TEST", "WAREHOUSE_ID", null,
                Map.of("DIRECTION", "IMPORT", "PROCESS_INSTANCE_ID", "p1")))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("16").selectable(true).build()));
        assertDoesNotThrow(() -> verifier.verify("TEST",
                Map.of("DIRECTION", "IMPORT", "PROCESS_INSTANCE_ID", "p1"), Map.of("WAREHOUSE_ID", "16"), null));
        verify(options).getOptions("TEST", "WAREHOUSE_ID", null,
                Map.of("DIRECTION", "IMPORT", "PROCESS_INSTANCE_ID", "p1"));
    }

    @Test
    void aNavigationNodeCannotBeSavedAsTheSelectedWarehouse() {
        schema();
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(DocTypeField.builder()
                .fieldKey("WAREHOUSE_ID").widget("TREESELECT").sourceKind("SQL").dependsOn("DOC_NO").status(1).build()));
        when(configs.fetch("TEST")).thenReturn(new DocTypeConfigDto());
        when(options.getOptions(eq("TEST"), eq("WAREHOUSE_ID"), isNull(), anyMap()))
                .thenReturn(List.of(DocFieldOptionDto.builder().value("6").selectable(false).build(),
                        DocFieldOptionDto.builder().value("16").selectable(true).build()));
        var createContext = Map.of("FORM_MODE", "CREATE");
        var navigationNode = Map.of("DOC_NO", "ROOT", "WAREHOUSE_ID", "6");
        assertThrows(ValidationException.class, () -> verifier.verify("TEST", createContext, navigationNode, null));
        assertDoesNotThrow(() -> verifier.verify("TEST", Map.of("FORM_MODE", "CREATE"),
                Map.of("DOC_NO", "ROOT", "WAREHOUSE_ID", "16"), null));
    }
}
