package com.fis.jobrunr.thread;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.IntegrationResult;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.service.IntegrationService;
import com.fis.jobrunr.thread.ApiTableSyncThread.TableConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chạy thật trên H2 (MODE=Oracle): kiểm câu MERGE/INSERT/DELETE/UPDATE mà tiến trình sinh ra. */
class ApiTableSyncThreadDbTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private JdbcTemplate jdbc;
    private IntegrationService integrationService;
    private ApiTableSyncThread thread;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:sync" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE SYNC_SUPPLIER (SUPPLIER_ID NUMBER PRIMARY KEY, SUPPLIER_CODE VARCHAR2(10) NOT NULL UNIQUE,"
                + " SUPPLIER_NAME VARCHAR2(5), TAX_CODE VARCHAR2(10), GOODS_ID NUMBER, STATUS NUMBER(1) DEFAULT 1,"
                + " SYNCED_AT DATE, CREATED_BY VARCHAR2(100), CREATED_AT TIMESTAMP, UPDATED_BY VARCHAR2(100),"
                + " UPDATED_AT TIMESTAMP)");
        jdbc.execute("CREATE SEQUENCE SEQ_SYNC_SUPPLIER START WITH 1000");
        jdbc.execute("CREATE TABLE SYNC_CONTRACT_GOODS (CONTRACT_GOODS_ID NUMBER PRIMARY KEY, CONTRACT_ID NUMBER NOT NULL,"
                + " QTY NUMBER, SYNCED_AT DATE)");
        jdbc.execute("CREATE SEQUENCE SEQ_SYNC_CONTRACT_GOODS START WITH 1000");
        jdbc.execute("CREATE TABLE GOODS (GOODS_ID NUMBER PRIMARY KEY, GOODS_CODE VARCHAR2(10))");
        jdbc.update("INSERT INTO GOODS VALUES (7, 'G7')");

        integrationService = mock(IntegrationService.class);
        ItgEndpointRepository endpoints = mock(ItgEndpointRepository.class);
        ItgEndpoint sync = new ItgEndpoint();
        sync.setEndpointType("EXTERNAL_SYNC");
        when(endpoints.findByCodeAndActive(any(), eq(1))).thenReturn(Optional.of(sync));
        thread = new ApiTableSyncThread(jdbc, mapper, integrationService, endpoints);
    }

    // ---------- helpers ----------

    private static Map<String, Object> rec(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    private void apiReturns(Map<String, Object>... rows) {
        when(integrationService.execute(eq("EP"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("items", List.of(rows)), "{}"));
    }

    private static Map<String, Object> supplierCfg() {
        return rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("code", "SUPPLIER_CODE", "name", "SUPPLIER_NAME", "tax", "TAX_CODE"),
                "keyColumns", List.of("SUPPLIER_CODE"), "idColumn", "SUPPLIER_ID");
    }

    private void sync(Map<String, Object> cfg) {
        sync(cfg, 500);
    }

    private void sync(Map<String, Object> cfg, int batchSize) {
        thread.syncTable(mapper.convertValue(cfg, TableConfig.class), null, batchSize);
    }

    private Map<String, Object> row(String table, String where) {
        return jdbc.queryForMap("SELECT * FROM " + table + " WHERE " + where);
    }

    private int status(String supplierCode) {
        return ((Number) row("SYNC_SUPPLIER", "SUPPLIER_CODE='" + supplierCode + "'").get("STATUS")).intValue();
    }

    private long count(String table) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Long.class);
    }

    // ---------- MERGE / INSERT ----------

    @Test
    @SuppressWarnings("unchecked")
    void merge_insertsThenUpdates_keepsIdStable_andFillsAudit() {
        apiReturns(rec("code", "A", "name", "one", "tax", "T1"));
        sync(supplierCfg());
        Object firstId = row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'").get("SUPPLIER_ID");

        apiReturns(rec("code", "A", "name", "two", "tax", "T1"));
        sync(supplierCfg());

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
        Map<String, Object> a = row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'");
        assertThat(a).containsEntry("SUPPLIER_ID", firstId);
        assertThat(a).containsEntry("SUPPLIER_NAME", "two");
        assertThat(a).containsEntry("CREATED_BY", "SYNC_JOB");
        assertThat(a).containsEntry("UPDATED_BY", "SYNC_JOB");
        assertThat(a).extractingByKey("SYNCED_AT").isNotNull();
    }

    @Test
    @SuppressWarnings("unchecked")
    void absentFieldKeepsOldValue_explicitNullWritesNull() {
        apiReturns(rec("code", "A", "name", "one", "tax", "T1"));
        sync(supplierCfg());

        // "tax" vắng -> giữ T1 ; "name" null tường minh -> NULL
        apiReturns(rec("code", "A", "name", null));
        sync(supplierCfg());

        Map<String, Object> a = row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'");
        assertThat(a).containsEntry("TAX_CODE", "T1");
        assertThat(a).containsEntry("SUPPLIER_NAME", null);
    }

    @Test
    @SuppressWarnings("unchecked")
    void autoMap_skipsIdColumns_sourceIdDoesNotLandInSequenceColumn() {
        apiReturns(rec("supplierId", 99, "supplierCode", "A", "supplierName", "n"));
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP", "autoMap", true,
                "keyColumns", List.of("SUPPLIER_CODE"), "idColumn", "SUPPLIER_ID");

        sync(cfg);

        Map<String, Object> a = row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'");
        assertThat(((Number) a.get("SUPPLIER_ID")).longValue()).isNotEqualTo(99L).isGreaterThanOrEqualTo(1000L);
        assertThat(a).containsEntry("SUPPLIER_NAME", "n");
    }

    @Test
    @SuppressWarnings("unchecked")
    void sourceId_asPrimaryKey_whenMappedExplicitly() {
        apiReturns(rec("id", 99, "code", "A"));
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("id", "SUPPLIER_ID", "code", "SUPPLIER_CODE"), "keyColumns", List.of("SUPPLIER_ID"));

        sync(cfg);
        sync(cfg);

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
        assertThat(((Number) row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'").get("SUPPLIER_ID")).longValue()).isEqualTo(99L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void noKeyColumns_insertsEveryTime() {
        apiReturns(rec("code", "A"));
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("code", "SUPPLIER_CODE"), "idColumn", "SUPPLIER_ID");
        sync(cfg);

        apiReturns(rec("code", "B"));
        sync(cfg);

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(2);
    }

    @Test
    void requiresFieldMapOrAutoMap() {
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP", "keyColumns", List.of("SUPPLIER_CODE"));

        assertThatThrownBy(() -> sync(cfg)).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("fieldMap");
    }

    @Test
    void run_rejectsUnknownParamKeys() {
        thread.setParams(rec("tables", List.of(rec("table", "SYNC_SUPPLIER", "endpoint", "EP", "url", "http://x"))));

        assertThatThrownBy(() -> thread.run()).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("url");
    }

    // ---------- lookups ----------

    @Test
    @SuppressWarnings("unchecked")
    void lookup_resolvesCodeToId_andSkipsUnknownCodeInKeyedMode() {
        apiReturns(rec("code", "A", "goods", "G7"), rec("code", "B", "goods", "NOPE"));
        Map<String, Object> cfg = supplierCfg();
        cfg.put("lookups", List.of(rec("column", "GOODS_ID", "field", "goods", "table", "GOODS",
                "codeColumn", "GOODS_CODE", "idColumn", "GOODS_ID")));

        sync(cfg);

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
        assertThat(((Number) row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'").get("GOODS_ID")).longValue()).isEqualTo(7L);
    }

    // ---------- replaceBy / replaceAll ----------

    private static Map<String, Object> goodsCfg(Object... extra) {
        Map<String, Object> cfg = rec("table", "SYNC_CONTRACT_GOODS", "endpoint", "EP",
                "fieldMap", rec("contractId", "CONTRACT_ID", "qty", "QTY"),
                "idColumn", "CONTRACT_GOODS_ID", "regenerateId", true);
        for (int i = 0; i < extra.length; i += 2) {
            cfg.put((String) extra[i], extra[i + 1]);
        }
        return cfg;
    }

    @Test
    @SuppressWarnings("unchecked")
    void replaceBy_replacesChildrenOfPresentParentsOnly() {
        apiReturns(rec("contractId", 1, "qty", 1), rec("contractId", 1, "qty", 2), rec("contractId", 2, "qty", 3));
        sync(goodsCfg("replaceBy", "CONTRACT_ID"));

        apiReturns(rec("contractId", 1, "qty", 9));
        sync(goodsCfg("replaceBy", "CONTRACT_ID"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_ID = 1", Long.class))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT QTY FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_ID = 1", Long.class))
                .isEqualTo(9);
        // cha 2 không có mặt lần này -> con cũ còn nguyên (giới hạn đã biết của replaceBy)
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_ID = 2", Long.class))
                .isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void replaceAll_alsoClearsParentsWithNoChildrenLeft() {
        apiReturns(rec("contractId", 1, "qty", 1), rec("contractId", 2, "qty", 3));
        sync(goodsCfg("replaceAll", true));

        apiReturns(rec("contractId", 1, "qty", 1));
        sync(goodsCfg("replaceAll", true));

        assertThat(count("SYNC_CONTRACT_GOODS")).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_ID = 2", Long.class))
                .isZero();
    }

    @Test
    void replaceWithSequenceId_requiresExplicitRegenerateId() {
        Map<String, Object> cfg = goodsCfg("replaceBy", "CONTRACT_ID");
        cfg.remove("regenerateId");

        assertThatThrownBy(() -> sync(cfg)).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ID nguồn");
    }

    @Test
    @SuppressWarnings("unchecked")
    void replaceMode_refusesToDeleteWhenAnyRecordIsSkipped() {
        apiReturns(rec("contractId", 1, "qty", 1));
        sync(goodsCfg("replaceBy", "CONTRACT_ID"));

        // bản ghi thứ hai thiếu contractId (khoá cha) -> bị bỏ -> KHÔNG được xoá dòng cũ
        apiReturns(rec("contractId", 1, "qty", 5), rec("qty", 6));
        Map<String, Object> cfg = goodsCfg("replaceBy", "CONTRACT_ID");
        assertThatThrownBy(() -> sync(cfg))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("bỏ qua");

        assertThat(jdbc.queryForObject("SELECT QTY FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_ID = 1", Long.class))
                .isEqualTo(1);
    }

    // ---------- softDelete ----------

    private void seedSupplier(long id, String code, int status, String syncedAt) {
        jdbc.update("INSERT INTO SYNC_SUPPLIER (SUPPLIER_ID, SUPPLIER_CODE, STATUS, SYNCED_AT) VALUES (?, ?, ?, "
                + "TIMESTAMP '" + syncedAt + "')", id, code, status);
    }

    private static Map<String, Object> softDeleteCfg() {
        Map<String, Object> cfg = supplierCfg();
        cfg.put("softDelete", true);
        return cfg;
    }

    @Test
    @SuppressWarnings("unchecked")
    void softDelete_deactivatesMissing_reactivatesReturned_andNeverHitsJustSyncedRows() {
        seedSupplier(1, "A", 1, "2020-01-01 00:00:00");
        seedSupplier(2, "B", 1, "2020-01-01 00:00:00");
        seedSupplier(3, "C", 0, "2020-01-01 00:00:00");

        apiReturns(rec("code", "A", "name", "a"), rec("code", "C", "name", "c"), rec("code", "D", "name", "d"));
        sync(softDeleteCfg());

        assertThat(status("A")).isEqualTo(1);
        assertThat(status("B")).isZero();
        assertThat(status("C")).isEqualTo(1);
        // dòng vừa chèn cũng phải còn hiệu lực (hồi quy: mốc có phần lẻ giây làm khoá nhầm dòng vừa ghi)
        assertThat(status("D")).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void softDelete_skippedWhenAnyRecordIsSkipped() {
        seedSupplier(2, "B", 1, "2020-01-01 00:00:00");

        apiReturns(rec("code", "A", "name", "a"), rec("name", "no-key"));
        sync(softDeleteCfg());

        assertThat(status("B")).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void emptyResponse_neverSoftDeletesOrReplaces() {
        seedSupplier(2, "B", 1, "2020-01-01 00:00:00");
        apiReturns();

        sync(softDeleteCfg());

        assertThat(status("B")).isEqualTo(1);
    }

    @Test
    void dbMark_isTruncatedToWholeSeconds() {
        Timestamp mark = thread.currentDbSecond();

        assertThat(mark.getNanos()).isZero();
    }

    // ---------- Transaction ----------

    @Test
    @SuppressWarnings("unchecked")
    void rollsBackWholeTable_andReportsKeyOfFailingRow() {
        // batchSize=1: 2 dòng đầu đã chạy xong ở batch riêng khi dòng thứ 3 (tên quá dài) làm hỏng.
        apiReturns(rec("code", "OK1", "name", "a"), rec("code", "OK2", "name", "b"),
                rec("code", "BAD", "name", "this-is-too-long"));

        Map<String, Object> cfg = supplierCfg();
        assertThatThrownBy(() -> sync(cfg, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("rollback")
                .hasMessageContaining("SUPPLIER_CODE=BAD");

        assertThat(count("SYNC_SUPPLIER")).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void run_continuesOtherTables_thenFailsJobWithFailedTableNames() {
        apiReturns(rec("code", "OK1", "name", "toolongname"));
        Map<String, Object> bad = supplierCfg();
        Map<String, Object> good = rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("code", "SUPPLIER_CODE"), "keyColumns", List.of("SUPPLIER_CODE"),
                "idColumn", "SUPPLIER_ID");
        List<Object> tables = new ArrayList<>(List.of(bad));
        // bảng thứ hai cùng endpoint nhưng chỉ map cột code -> ghi được
        tables.add(good);
        thread.setParams(rec("tables", tables));

        assertThatThrownBy(() -> thread.run()).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SYNC_SUPPLIER");

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
        assertThat(row("SYNC_SUPPLIER", "SUPPLIER_CODE='OK1'")).containsEntry("SUPPLIER_NAME", null);
    }

    // ---------- Hồi quy từ lượt rà soát ----------

    /** Khoá "" = NULL trong Oracle: MERGE không bao giờ khớp -> chèn trùng mỗi lần. Phải bỏ bản ghi. */
    @Test
    @SuppressWarnings("unchecked")
    void blankKey_isSkipped_notWritten() {
        apiReturns(rec("code", "", "name", "x"), rec("code", "   ", "name", "y"), rec("code", "A", "name", "z"));

        sync(supplierCfg());

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
    }

    /**
     * Batch hỏng giữa chừng để lại các dòng đã ghi dở. Không quay về savepoint thì dò lại từng dòng sẽ báo nhầm
     * cả dòng #1 (INSERT trùng chính bản vừa ghi dở). Chỉ dòng #3 (trùng khoá thật) được phép bị báo.
     */
    @Test
    @SuppressWarnings("unchecked")
    void failingRowDiagnosis_doesNotBlameRowsThatWereWrittenByTheFailedBatch() {
        apiReturns(rec("code", "A"), rec("code", "B"), rec("code", "A"));
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("code", "SUPPLIER_CODE"), "idColumn", "SUPPLIER_ID");

        assertThatThrownBy(() -> sync(cfg, 10))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bản ghi #3")
                .hasMessageNotContaining("bản ghi #1")
                .hasMessageNotContaining("bản ghi #2");
        assertThat(count("SYNC_SUPPLIER")).isZero();
    }

    /** Cùng khoá xuất hiện 3 lần với tập trường khác nhau: bản ghi đứng SAU CÙNG phải thắng (ghi đúng thứ tự API). */
    @Test
    @SuppressWarnings("unchecked")
    void duplicateKeyWithDifferentFieldSets_lastRecordWins() {
        apiReturns(rec("code", "A", "name", "n1", "tax", "T"), rec("code", "A", "name", "n2"),
                rec("code", "A", "name", "n3", "tax", "T"));

        sync(supplierCfg());

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
        assertThat(row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'")).containsEntry("SUPPLIER_NAME", "n3");
    }

    @Test
    void sameTableInTwoEntries_withSoftDelete_isRejectedBeforeAnyApiCall() {
        Map<String, Object> active = softDeleteCfg();
        Map<String, Object> closed = supplierCfg();

        thread.setParams(rec("tables", List.of(active, closed)));

        assertThatThrownBy(() -> thread.run()).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("SYNC_SUPPLIER").hasMessageContaining("softDelete");
        org.mockito.Mockito.verifyNoInteractions(integrationService);
    }

    @Test
    @SuppressWarnings("unchecked")
    void disabledEntry_isSkipped_andDoesNotCountAsSharedTable() {
        apiReturns(rec("code", "A", "name", "n"));
        Map<String, Object> off = supplierCfg();
        off.put("enabled", false);
        thread.setParams(rec("tables", List.of(softDeleteCfg(), off)));

        thread.run();

        assertThat(count("SYNC_SUPPLIER")).isEqualTo(1);
    }

    /** Mã khớp nhiều dòng: chọn đại một dòng sẽ gắn nhầm ID mà không ai biết -> bỏ bản ghi. */
    @Test
    @SuppressWarnings("unchecked")
    void lookup_ambiguousCode_isSkipped() {
        jdbc.update("INSERT INTO GOODS VALUES (8, 'G7')");
        apiReturns(rec("code", "A", "goods", "G7"));
        Map<String, Object> cfg = supplierCfg();
        cfg.put("lookups", List.of(rec("column", "GOODS_ID", "field", "goods", "table", "GOODS",
                "codeColumn", "GOODS_CODE", "idColumn", "GOODS_ID")));

        sync(cfg);

        assertThat(count("SYNC_SUPPLIER")).isZero();
    }

    /** Vừa lưu mã (fieldMap) vừa tra ID (lookup) từ cùng một trường API. */
    @Test
    @SuppressWarnings("unchecked")
    void lookupField_canAlsoBeMappedExplicitly() {
        apiReturns(rec("code", "A", "goods", "G7"));
        Map<String, Object> cfg = rec("table", "SYNC_SUPPLIER", "endpoint", "EP",
                "fieldMap", rec("code", "SUPPLIER_CODE", "goods", "TAX_CODE"),
                "keyColumns", List.of("SUPPLIER_CODE"), "idColumn", "SUPPLIER_ID",
                "lookups", List.of(rec("column", "GOODS_ID", "field", "goods", "table", "GOODS",
                        "codeColumn", "GOODS_CODE", "idColumn", "GOODS_ID")));

        sync(cfg);

        Map<String, Object> a = row("SYNC_SUPPLIER", "SUPPLIER_CODE='A'");
        assertThat(a).containsEntry("TAX_CODE", "G7");
        assertThat(((Number) a.get("GOODS_ID")).longValue()).isEqualTo(7L);
    }
}
