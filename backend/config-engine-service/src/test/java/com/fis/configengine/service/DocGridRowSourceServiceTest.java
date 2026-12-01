package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fis.configengine.entity.DocTypeGrid;
import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/**
 * Lưới có nguồn: nhận biết nguồn SQL, tách tên ô cha, chuyển dòng SQL thành dòng lưới.
 */
class DocGridRowSourceServiceTest {

    private static DocTypeGrid grid(String kind, String ref) {
        return DocTypeGrid.builder().gridKey("GOODS").sourceKind(kind).sourceRef(ref).build();
    }

    @Test
    void sqlSourceNeedsKindAndStatement() {
        assertTrue(DocGridRowSourceService.isSqlSource(grid("SQL", "SELECT 1 AS A FROM dual")));
        assertTrue(DocGridRowSourceService.isSqlSource(grid(" sql ", "SELECT 1 AS A FROM dual")));
        assertFalse(DocGridRowSourceService.isSqlSource(grid("MANUAL", "SELECT 1 AS A FROM dual")));
        assertFalse(DocGridRowSourceService.isSqlSource(grid("SQL", "  ")));
        assertFalse(DocGridRowSourceService.isSqlSource(grid(null, null)));
        assertFalse(DocGridRowSourceService.isSqlSource(null));
    }

    @Test
    void sourceParamsAreParentFieldKeysUpperCasedOnce() {
        DocTypeGrid g = grid("SQL", "SELECT g.GOODS_ID AS GOODS_ID FROM SYNC_CONTRACT_GOODS g "
                + "WHERE g.CONTRACT_NO = :contract_no AND (:CONTRACT_NO IS NULL OR g.NOTE <> ':NOT_A_PARAM')");
        assertEquals(List.of("CONTRACT_NO"), DocGridRowSourceService.sourceParams(g));
    }

    @Test
    void sourceParamsExcludeSystemUsername() {
        DocTypeGrid g = grid("SQL", "SELECT x.A AS A FROM t x WHERE x.U = :CURRENT_USERNAME AND x.C = :CONTRACT_NO");
        assertEquals(List.of("CONTRACT_NO"), DocGridRowSourceService.sourceParams(g));
    }

    @Test
    void sourceParamsEmptyForManualOrStaticRows() {
        assertEquals(List.of(), DocGridRowSourceService.sourceParams(grid("MANUAL", null)));
        assertEquals(List.of(), DocGridRowSourceService.sourceParams(
                grid("SQL", "SELECT 'Tình trạng bên ngoài' AS INSPECTION_CONTENT FROM dual")));
    }

    @Test
    void rowKeepsOnlyGridColumnsKeyedByUpperCaseFieldKey() {
        Map<String, String> row = DocGridRowSourceService.toRow(
                Arrays.asList("goods_id", "MFG_YEAR", "NOT_A_COLUMN", null),
                Arrays.asList(new BigDecimal("12.0"), "2026", "x", "y"),
                Set.of("GOODS_ID", "MFG_YEAR", "ORIGIN"));
        assertEquals(Map.of("GOODS_ID", "12", "MFG_YEAR", "2026"), row);
    }

    @Test
    void rowKeepsNullValuesOfGridColumns() {
        Map<String, String> row = DocGridRowSourceService.toRow(
                List.of("ORIGIN"), Arrays.asList((Object) null), Set.of("ORIGIN"));
        assertTrue(row.containsKey("ORIGIN"));
        assertEquals(null, row.get("ORIGIN"));
    }
}
