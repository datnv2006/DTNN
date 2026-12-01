package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** FIRST_ROW(GRID.TEN[, GRID.DON_VI]): cột danh sách "Người giao mẫu" / "Đại diện tổ chức TN" của BBBGM lấy từ dòng đầu của bảng thành phần. */
class DocFirstRowDefaultsTest {

    private DocTypeRepository types;
    private DocTypeFieldRepository fields;
    private NamedParameterJdbcTemplate jdbc;
    private DocAggregateDefaults service;

    @BeforeEach
    void setUp() {
        types = mock(DocTypeRepository.class);
        fields = mock(DocTypeFieldRepository.class);
        jdbc = mock(NamedParameterJdbcTemplate.class);
        when(types.findByCodeIgnoreCase("BBBGM")).thenReturn(Optional.of(DocType.builder().docTypeId(1L).build()));
        when(fields.findByDocTypeId(1L)).thenReturn(List.of(
                DocTypeField.builder().fieldKey("HANDOVER_REP_NAME").widget("LABEL").visibleWhen("FALSE").defaultExpr("FIRST_ROW(HANDOVER_REPS.MEMBER_NAME)").status(1).build(),
                DocTypeField.builder().fieldKey("LAB_REP_NAME").widget("LABEL").visibleWhen("FALSE")
                        .defaultExpr("FIRST_ROW(LAB_REPS.MEMBER_NAME, LAB_REPS.MEMBER_ORG)").status(1).build(),
                DocTypeField.builder().gridKey("HANDOVER_REPS").fieldKey("MEMBER_NAME").sourceKind("SIGNER").status(1).build(),
                DocTypeField.builder().gridKey("LAB_REPS").fieldKey("MEMBER_NAME").status(1).build(),
                DocTypeField.builder().fieldKey("TOTAL").widget("LABEL").defaultExpr("ROW_COUNT(LAB_REPS)").status(1).build()));
        service = new DocAggregateDefaults(types, fields, jdbc);
    }

    private static Map<String, String> row(String... kv) {
        Map<String, String> m = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            m.put(kv[i], kv[i + 1]);
        }
        return m;
    }

    @Test
    void takesTheFirstNamedRowAndResolvesTheSignerUsernameToFullName() {
        when(jdbc.queryForList(anyString(), anyMap(), eq(String.class))).thenReturn(List.of("Nguyễn Văn Thủ"));
        var attrs = service.apply("BBBGM", Map.of("DOC_NO", "BB-1"), Map.of(
                "HANDOVER_REPS", List.of(row("MEMBER_NAME", " "), row("MEMBER_NAME", "thukho01"), row("MEMBER_NAME", "khac")),
                "LAB_REPS", List.of(row("MEMBER_NAME", "Trần Văn Lab", "MEMBER_ORG", "Viện Kiểm nghiệm"))));
        assertEquals("Nguyễn Văn Thủ", attrs.get("HANDOVER_REP_NAME"));
        assertEquals("Trần Văn Lab (Viện Kiểm nghiệm)", attrs.get("LAB_REP_NAME"));
        assertEquals("BB-1", attrs.get("DOC_NO"));
        assertEquals("1", attrs.get("TOTAL"));
    }

    @Test
    void typedNameWithoutOrganisationHasNoBrackets_andNonSignerColumnIsNeverLookedUp() {
        var attrs = service.apply("BBBGM", Map.of(), Map.of("LAB_REPS", List.of(row("MEMBER_NAME", "Lê Văn B", "MEMBER_ORG", ""))));
        assertEquals("Lê Văn B", attrs.get("LAB_REP_NAME"));
        assertFalse(attrs.containsKey("HANDOVER_REP_NAME"), "lưới Bên bàn giao mẫu không có trong lần gửi ⇒ giữ giá trị cũ");
    }

    @Test
    void gridSentWithoutAnyNamedPersonClearsTheOldValue() {
        var attrs = service.apply("BBBGM", Map.of("HANDOVER_REP_NAME", "Cũ"), Map.of("HANDOVER_REPS", List.of(row("MEMBER_NAME", ""))));
        assertEquals("", attrs.get("HANDOVER_REP_NAME"));
    }

    @Test
    void unknownOrAmbiguousUsernameKeepsTheStoredValue() {
        when(jdbc.queryForList(anyString(), anyMap(), eq(String.class))).thenReturn(List.of());
        assertEquals("ai-do", service.apply("BBBGM", Map.of(), Map.of("HANDOVER_REPS", List.of(row("MEMBER_NAME", "ai-do")))).get("HANDOVER_REP_NAME"));
        when(jdbc.queryForList(anyString(), anyMap(), eq(String.class))).thenReturn(List.of("A", "B"));
        assertEquals("ai-do", service.apply("BBBGM", Map.of(), Map.of("HANDOVER_REPS", List.of(row("MEMBER_NAME", "ai-do")))).get("HANDOVER_REP_NAME"));
    }

    @Test
    void withoutJdbcTheStoredUsernameIsKept() {
        var plain = new DocAggregateDefaults(types, fields);
        assertEquals("thukho01", plain.apply("BBBGM", Map.of(), Map.of("HANDOVER_REPS", List.of(row("MEMBER_NAME", "thukho01")))).get("HANDOVER_REP_NAME"));
    }

    @Test
    void documentsWithoutFirstRowFieldsAreUntouched() {
        when(types.findByCodeIgnoreCase("PNK")).thenReturn(Optional.of(DocType.builder().docTypeId(2L).build()));
        when(fields.findByDocTypeId(2L)).thenReturn(List.of(
                DocTypeField.builder().fieldKey("NOTE").widget("TEXTAREA").status(1).build(),
                DocTypeField.builder().gridKey("GOODS").fieldKey("QTY").status(1).build()));
        Map<String, String> attrs = Map.of("NOTE", "x");
        assertSame(attrs.get("NOTE"), service.apply("PNK", attrs, Map.of("GOODS", List.of(row("QTY", "1")))).get("NOTE"));
        assertEquals(Map.of("NOTE", "x"), service.apply("PNK", attrs, Map.of("GOODS", List.of(row("QTY", "1")))));
    }

    /** LXK (checklist xuất hàng 3.2): cột danh sách Đơn giá lấy giá của dòng hàng đầu tiên có giá — dùng cho SỐ, không chỉ tên người. */
    @Test
    void firstRowCanCarryAPlainNumber_skippingRowsWithoutAValue() {
        when(types.findByCodeIgnoreCase("LXK")).thenReturn(Optional.of(DocType.builder().docTypeId(3L).build()));
        when(fields.findByDocTypeId(3L)).thenReturn(List.of(
                DocTypeField.builder().fieldKey("UNIT_PRICE").widget("LABEL").visibleWhen("FALSE")
                        .defaultExpr("FIRST_ROW(GOODS.UNIT_PRICE)").status(1).build(),
                DocTypeField.builder().gridKey("GOODS").fieldKey("UNIT_PRICE").widget("LABEL").status(1).build()));

        var attrs = service.apply("LXK", Map.of("DOC_NO", "LXK-1"), Map.of(
                "GOODS", List.of(row("UNIT_PRICE", " "), row("UNIT_PRICE", "13500"), row("UNIT_PRICE", "99999"))));

        assertEquals("13500", attrs.get("UNIT_PRICE"));
        assertEquals("LXK-1", attrs.get("DOC_NO"));
        assertEquals("", service.apply("LXK", Map.of("UNIT_PRICE", "cũ"), Map.of("GOODS", List.of(row("UNIT_PRICE", "")))).get("UNIT_PRICE"));
        assertEquals("giữ", service.apply("LXK", Map.of("UNIT_PRICE", "giữ"), Map.of("OTHER", List.of(row("X", "1")))).get("UNIT_PRICE"));
    }
}
