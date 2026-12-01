package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.service.DocFieldOptionService;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DocFieldPolicyServiceTest {

    private final DocFieldOptionService optionService = mock(DocFieldOptionService.class);
    private final DocFieldPolicyService service = new DocFieldPolicyService(optionService);

    private static DocTypeFieldConfigDto field(String key, String readonlyWhen, String defaultExpr) {
        DocTypeFieldConfigDto f = new DocTypeFieldConfigDto();
        f.setFieldKey(key);
        f.setReadonlyWhen(readonlyWhen);
        f.setDefaultExpr(defaultExpr);
        return f;
    }

    private static DocTypeConfigDto config(DocTypeFieldConfigDto... fields) {
        DocTypeConfigDto c = new DocTypeConfigDto();
        c.setFields(List.of(fields));
        return c;
    }

    private static DocHeaderDto dtoWith(Map<String, String> attrs) {
        DocHeaderDto dto = new DocHeaderDto();
        dto.setAttrs(attrs == null ? null : new LinkedHashMap<>(attrs));
        return dto;
    }

    @Test
    void create_fillsDefaultOnlyWhenClientLeftEmpty() {
        DocHeaderDto dto = dtoWith(Map.of("NOTE", "người dùng nhập"));
        service.apply(config(field("STATUS_TEXT", null, "'Mới'"), field("NOTE", null, "'mặc định'")),
                dto, Map.of(), "IMPORT", false);
        assertEquals("Mới", dto.getAttrs().get("STATUS_TEXT"));
        assertEquals("người dùng nhập", dto.getAttrs().get("NOTE"));
    }

    private static DocTypeFieldConfigDto hiddenUnless(String key, String visibleWhen) {
        DocTypeFieldConfigDto f = field(key, null, null);
        f.setVisibleWhen(visibleWhen);
        return f;
    }

    @Test
    void edit_hiddenFieldKeepsStoredValueByDefault() {
        DocHeaderDto dto = dtoWith(Map.of("KIND", "B", "LEGAL_BASIS", ""));
        service.apply(config(field("KIND", null, null), hiddenUnless("LEGAL_BASIS", "KIND='A'")),
                dto, Map.of("KIND", "A", "LEGAL_BASIS", "căn cứ cũ"), "IMPORT", true);
        assertFalse(dto.getAttrs().containsKey("LEGAL_BASIS"));
    }

    @Test
    void edit_clearHiddenOnSaveBlanksHiddenField() {
        DocHeaderDto dto = dtoWith(Map.of("KIND", "B", "LEGAL_BASIS", ""));
        service.apply(config(field("KIND", null, null), hiddenUnless("LEGAL_BASIS", "KIND='A'")),
                dto, Map.of("KIND", "A", "LEGAL_BASIS", "căn cứ cũ"), "IMPORT", true, true);
        assertEquals("", dto.getAttrs().get("LEGAL_BASIS"));
    }

    @Test
    void edit_clearHiddenOnSaveKeepsVisibleAndAlwaysHiddenFields() {
        DocHeaderDto dto = dtoWith(Map.of("KIND", "A", "LEGAL_BASIS", "mới", "SYS_KEY", "x"));
        service.apply(config(field("KIND", null, null), hiddenUnless("LEGAL_BASIS", "KIND='A'"),
                        hiddenUnless("SYS_KEY", "FALSE")),
                dto, Map.of("KIND", "A", "LEGAL_BASIS", "cũ", "SYS_KEY", "x"), "IMPORT", true, true);
        assertEquals("mới", dto.getAttrs().get("LEGAL_BASIS"));
        assertEquals("x", dto.getAttrs().get("SYS_KEY"));
    }

    @Test
    void create_createsAttrsMapWhenClientSentNone() {
        DocHeaderDto dto = dtoWith(null);
        service.apply(config(field("STATUS_TEXT", null, "'Mới'")), dto, Map.of(), "IMPORT", false);
        assertEquals("Mới", dto.getAttrs().get("STATUS_TEXT"));
    }

    @Test
    void create_aggregateDefaultReadsGrid() {
        DocHeaderDto dto = dtoWith(Map.of());
        dto.setGridAttrs(Map.of("GOODS", List.of(Map.of("QTY", "2"), Map.of("QTY", "3"))));
        service.apply(config(field("TOTAL_QTY", null, "SUM(GOODS.QTY)"), field("LINES", null, "ROW_COUNT(GOODS)")),
                dto, Map.of(), "IMPORT", false);
        assertEquals("5", dto.getAttrs().get("TOTAL_QTY"));
        assertEquals("2", dto.getAttrs().get("LINES"));
    }

    @Test
    void create_laterDefaultCanCopyEarlierOne() {
        DocHeaderDto dto = dtoWith(Map.of());
        service.apply(config(field("A", null, "'x'"), field("B", null, "A")), dto, Map.of(), "IMPORT", false);
        assertEquals("x", dto.getAttrs().get("B"));
    }

    @Test
    void edit_neverAppliesDefault() {
        DocHeaderDto dto = dtoWith(Map.of());
        service.apply(config(field("STATUS_TEXT", null, "'Mới'")), dto, Map.of(), "IMPORT", true);
        assertNull(dto.getAttrs().get("STATUS_TEXT"));
    }

    @Test
    void edit_conditionalReadonlyKeepsStoredValue() {
        DocHeaderDto dto = dtoWith(Map.of("CONTRACT_NO", "SỬA LÉN", "NOTE", "ghi chú mới"));
        service.apply(config(field("CONTRACT_NO", "FORM_MODE = 'EDIT'", null)),
                dto, Map.of("CONTRACT_NO", "HD-01"), "IMPORT", true);
        // key bị bỏ khỏi attrs ⇒ upsertAttrs không đụng ⇒ DB giữ HD-01
        assertFalse(dto.getAttrs().containsKey("CONTRACT_NO"));
        assertEquals("ghi chú mới", dto.getAttrs().get("NOTE"));
    }

    @Test
    void readonlyAlwaysIsLeftToFrontend() {
        DocHeaderDto dto = dtoWith(Map.of("AUTO_FILLED", "từ tra cứu"));
        service.apply(config(field("AUTO_FILLED", "ALWAYS", null)), dto, Map.of(), "IMPORT", true);
        assertTrue(dto.getAttrs().containsKey("AUTO_FILLED"));
    }

    @Test
    void create_readonlyFieldIsDroppedThenDefaulted() {
        DocHeaderDto dto = dtoWith(Map.of("SEQ", "client tự đặt"));
        service.apply(config(field("SEQ", "FORM_MODE = 'CREATE'", "'AUTO'")), dto, Map.of(), "IMPORT", false);
        assertEquals("AUTO", dto.getAttrs().get("SEQ"));
    }

    @Test
    void readonlyConditionFalse_keepsClientValue() {
        DocHeaderDto dto = dtoWith(Map.of("CONTRACT_NO", "HD-02"));
        service.apply(config(field("CONTRACT_NO", "FORM_MODE = 'CREATE'", null)),
                dto, Map.of("CONTRACT_NO", "HD-01"), "IMPORT", true);
        assertEquals("HD-02", dto.getAttrs().get("CONTRACT_NO"));
    }

    // G1-2 29/10: BCKQ nhập — Số QĐ cấp thực hiện SOURCE_VALUE() khoá theo READONLY_WHEN DIRECTION='IMPORT', cây điền sẵn.
    private static DocTypeConfigDto bckq() {
        DocTypeConfigDto c = config(field("DECISION_NO", "DIRECTION='IMPORT'", "SOURCE_VALUE()"));
        c.setCode("BCKQ");
        return c;
    }

    @Test
    void create_conditionallyLockedSourceFieldKeepsClientValueThatIsInTheSource() {
        when(optionService.containsOption(eq("BCKQ"), eq("DECISION_NO"), any(), eq("QD-01"))).thenReturn(true);
        DocHeaderDto dto = dtoWith(Map.of("DECISION_NO", "QD-01"));
        service.apply(bckq(), dto, Map.of(), "IMPORT", false);
        assertEquals("QD-01", dto.getAttrs().get("DECISION_NO"));
    }

    @Test
    void create_conditionallyLockedSourceFieldDropsClientValueOutsideTheSource() {
        when(optionService.containsOption(eq("BCKQ"), eq("DECISION_NO"), any(), eq("TU-NHAP"))).thenReturn(false);
        DocHeaderDto dto = dtoWith(Map.of("DECISION_NO", "TU-NHAP"));
        service.apply(bckq(), dto, Map.of(), "IMPORT", false);
        assertNull(dto.getAttrs().get("DECISION_NO"));
    }

    @Test
    void edit_conditionallyLockedSourceFieldKeepsTheStoredValue() {
        DocHeaderDto dto = dtoWith(Map.of("DECISION_NO", "QD-02"));
        service.apply(bckq(), dto, Map.of("DECISION_NO", "QD-01"), "IMPORT", true);
        assertFalse(dto.getAttrs().containsKey("DECISION_NO"));
    }

    @Test
    void create_exportDirectionDoesNotLockTheField() {
        DocHeaderDto dto = dtoWith(Map.of("DECISION_NO", "QDX-01"));
        service.apply(bckq(), dto, Map.of(), "EXPORT", false);
        assertEquals("QDX-01", dto.getAttrs().get("DECISION_NO"));
    }
}
