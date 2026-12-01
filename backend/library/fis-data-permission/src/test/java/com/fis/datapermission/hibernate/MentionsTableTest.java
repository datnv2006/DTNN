package com.fis.datapermission.hibernate;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** Sàng nhanh theo TÊN BẢNG trọn vẹn: không parse lại câu chỉ có cột trùng tiền tố (DOC_HEADER_ID, WAREHOUSE_ID). */
class MentionsTableTest {

    @Test
    void wholeIdentifierOnly() {
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT DA1_0.VALUE FROM DOC_ATTR DA1_0 WHERE DA1_0.DOC_HEADER_ID=?", "DOC_HEADER")).isFalse();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT W.WAREHOUSE_ID FROM STOCK W", "WAREHOUSE")).isFalse();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT 1 FROM DOC_HEADER DH WHERE DH.DOC_HEADER_ID=?", "DOC_HEADER")).isTrue();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT 1 FROM DTNN.DOC_HEADER", "doc_header")).isTrue();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT 1 FROM \"DOC_HEADER\" X", "DOC_HEADER")).isTrue();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT 1 FROM X_DOC_HEADER, DOC_HEADER$1", "DOC_HEADER")).isFalse();
        assertThat(DataPermissionStatementInspector.mentionsTable(
                "SELECT 1 FROM T WHERE A IN (SELECT 1 FROM WAREHOUSE)", "WAREHOUSE")).isTrue();
    }
}
