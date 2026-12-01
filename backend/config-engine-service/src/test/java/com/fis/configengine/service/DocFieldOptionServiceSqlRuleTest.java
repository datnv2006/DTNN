package com.fis.configengine.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Luật câu SQL nguồn chọn: chỉ một câu SELECT, không ghi/DDL, không ';'.
 */
class DocFieldOptionServiceSqlRuleTest {

    @Test
    void acceptsPlainSelectWithAliases() {
        assertTrue(DocFieldOptionService.isAllowedSql(
                "SELECT DISTINCT CONTRACT_NO AS VALUE, CONTRACT_NO AS LABEL FROM DOC_HEADER "
                        + "WHERE CONTRACT_NO IS NOT NULL AND STATUS = 1"));
    }

    @Test
    void acceptsSelectWithNamedParamAndKeywordInsideLiteral() {
        assertTrue(DocFieldOptionService.isAllowedSql(
                "select code as value, name as label from t where kind = :kind and note <> 'DELETE me'"));
    }

    @Test
    void rejectsBlankOrNull() {
        assertFalse(DocFieldOptionService.isAllowedSql(null));
        assertFalse(DocFieldOptionService.isAllowedSql("   "));
    }

    @Test
    void rejectsNonSelect() {
        assertFalse(DocFieldOptionService.isAllowedSql("DELETE FROM DOC_HEADER"));
        assertFalse(DocFieldOptionService.isAllowedSql("WITH x AS (SELECT 1 FROM dual) SELECT * FROM x"));
    }

    @Test
    void rejectsSemicolonAndStackedStatements() {
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT 1 AS VALUE FROM dual;"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT 1 FROM dual; DROP TABLE x"));
    }

    @Test
    void rejectsWriteKeywordsAndComments() {
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT * FROM t FOR UPDATE"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT a INTO b FROM t"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT 1 FROM dual -- hidden"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT /* x */ 1 FROM dual"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT DBMS_RANDOM.VALUE FROM dual"));
        assertFalse(DocFieldOptionService.isAllowedSql("SELECT UTL_HTTP.REQUEST('x') FROM dual"));
    }

    @Test
    void rejectsOverlongSql() {
        String longSql = "SELECT '" + "a".repeat(2100) + "' AS VALUE FROM dual";
        assertFalse(DocFieldOptionService.isAllowedSql(longSql));
    }
}
