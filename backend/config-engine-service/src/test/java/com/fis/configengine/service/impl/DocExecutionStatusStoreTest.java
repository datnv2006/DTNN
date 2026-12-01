package com.fis.configengine.service.impl;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** P6: đệm Trạng thái thực hiện giữa các request chỉ sống khi dấu thay đổi DB (MAX ORA_ROWSCN) không đổi. */
class DocExecutionStatusStoreTest {

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @AfterEach
    void reset() {
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(false);
        TransactionSynchronizationManager.setActualTransactionActive(false);
    }

    private void token(long value) {
        when(jdbc.queryForObject(DocExecutionStatusStore.TOKEN_SQL, Long.class)).thenReturn(value);
    }

    @Test
    void sameTokenSharesTheMapAndAnyChangeStartsAFreshOne() {
        DocExecutionStatusStore store = new DocExecutionStatusStore(jdbc, true, 60);
        token(10L);
        Map<Long, String> first = store.<String>shared().orElseThrow();
        first.put(1L, "HoanThanh");
        assertThat(store.<String>shared().orElseThrow()).isSameAs(first).containsEntry(1L, "HoanThanh");
        token(11L);
        assertThat(store.<String>shared().orElseThrow()).isNotSameAs(first).isEmpty();
    }

    @Test
    void tokenQueryReadsEveryTableTheComputationReadsThroughTheResultCache() {
        assertThat(DocExecutionStatusStore.TOKEN_SQL).startsWith("SELECT /*+ RESULT_CACHE */ GREATEST(")
                .contains("MAX(ORA_ROWSCN) FROM DOC_HEADER").contains("MAX(ORA_ROWSCN) FROM DOC_ATTR")
                .contains("MAX(ORA_ROWSCN) FROM DOC_CROSS_REF").contains("MAX(ORA_ROWSCN) FROM AP_DOMAIN")
                .endsWith(" FROM DUAL");
        // TOKEN_SQL viết hằng ⇒ khoá cho khớp đúng TABLES: mỗi bảng đúng một lần, không thừa bảng nào
        DocExecutionStatusStore.TABLES.forEach(t -> assertThat(DocExecutionStatusStore.TOKEN_SQL)
                .containsOnlyOnce("NVL((SELECT MAX(ORA_ROWSCN) FROM " + t + "), 0)"));
        assertThat(DocExecutionStatusStore.TOKEN_SQL.split("ORA_ROWSCN", -1)).hasSize(DocExecutionStatusStore.TABLES.size() + 1);
    }

    @Test
    void notUsedWhenDisabledInAWriteTransactionOrWhenTheTokenCannotBeRead() {
        token(10L);
        assertThat(new DocExecutionStatusStore(jdbc, false, 60).<String>shared()).isEmpty();
        DocExecutionStatusStore store = new DocExecutionStatusStore(jdbc, true, 60);
        TransactionSynchronizationManager.setActualTransactionActive(true);
        assertThat(store.<String>shared()).isEmpty();
        TransactionSynchronizationManager.setCurrentTransactionReadOnly(true);
        assertThat(store.<String>shared()).isPresent();
        reset();
        when(jdbc.queryForObject(DocExecutionStatusStore.TOKEN_SQL, Long.class))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db"));
        assertThat(store.<String>shared()).isEmpty();
    }

    @Test
    void clearDropsTheMap() {
        DocExecutionStatusStore store = new DocExecutionStatusStore(jdbc, true, 60);
        token(10L);
        Map<Long, String> first = store.<String>shared().orElseThrow();
        store.clear();
        assertThat(store.<String>shared().orElseThrow()).isNotSameAs(first);
    }
}
