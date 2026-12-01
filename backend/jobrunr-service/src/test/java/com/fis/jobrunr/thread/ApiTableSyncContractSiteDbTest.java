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

/**
 * Hợp đồng đồng bộ theo sheet Tích hợp PB8 (03/11): tiến trình ĐỘNG {@link ApiTableSyncThread} nhận được các cột mới của
 * {@code SYNC_CONTRACT} và danh sách điểm kho {@code SYNC_CONTRACT_SITE} (khớp {@code WAREHOUSE.CODE} → {@code WAREHOUSE_ID})
 * chỉ bằng cấu hình, không cần code riêng. Chạy thật trên H2 (MODE=Oracle).
 */
class ApiTableSyncContractSiteDbTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private JdbcTemplate jdbc;
    private IntegrationService integrationService;
    private ApiTableSyncThread thread;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:site" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE SYNC_CONTRACT (CONTRACT_ID NUMBER PRIMARY KEY, CONTRACT_NO VARCHAR2(50) NOT NULL UNIQUE,"
                + " REP_NAME VARCHAR2(150), REP_ID_NO VARCHAR2(20), REP_ID_ISSUE_DATE DATE, REP_ID_ISSUE_PLACE VARCHAR2(255),"
                + " RECEIVER_ORG_NAME VARCHAR2(255), RECEIVER_ADDRESS VARCHAR2(500), CARRIER_NAME VARCHAR2(255),"
                + " CARRIER_ADDRESS VARCHAR2(500), DECISION_NO VARCHAR2(50), STATUS NUMBER(1), SYNCED_AT DATE,"
                + " CREATED_BY VARCHAR2(100), CREATED_AT DATE, UPDATED_BY VARCHAR2(100), UPDATED_AT DATE)");
        jdbc.execute("CREATE TABLE SYNC_CONTRACT_GOODS (CONTRACT_GOODS_ID NUMBER PRIMARY KEY, CONTRACT_ID NUMBER NOT NULL,"
                + " QUANTITY NUMBER(18,3), REQUESTED_QTY NUMBER(18,3), UOM VARCHAR2(30))");
        jdbc.execute("CREATE TABLE SYNC_CONTRACT_SITE (CONTRACT_SITE_ID NUMBER PRIMARY KEY, CONTRACT_ID NUMBER NOT NULL,"
                + " SEQ_NO NUMBER(4), WAREHOUSE_ID NUMBER, SITE_CODE VARCHAR2(50), SITE_NAME VARCHAR2(255),"
                + " CREATED_BY VARCHAR2(100), CREATED_AT DATE, UPDATED_BY VARCHAR2(100), UPDATED_AT DATE)");
        jdbc.execute("CREATE SEQUENCE SEQ_SYNC_CONTRACT_SITE START WITH 1");
        jdbc.execute("CREATE TABLE WAREHOUSE (WAREHOUSE_ID NUMBER PRIMARY KEY, CODE VARCHAR2(30))");
        jdbc.update("INSERT INTO WAREHOUSE VALUES (9, 'DK-HN-01')");
        jdbc.update("INSERT INTO WAREHOUSE VALUES (10, 'DK-HN-02')");

        integrationService = mock(IntegrationService.class);
        ItgEndpointRepository endpoints = mock(ItgEndpointRepository.class);
        ItgEndpoint sync = new ItgEndpoint();
        sync.setEndpointType("EXTERNAL_SYNC");
        when(endpoints.findByCodeAndActive(any(), eq(1))).thenReturn(Optional.of(sync));
        thread = new ApiTableSyncThread(jdbc, mapper, integrationService, endpoints);
    }

    private static Map<String, Object> rec(Object... kv) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < kv.length; i += 2) {
            map.put((String) kv[i], kv[i + 1]);
        }
        return map;
    }

    @SafeVarargs
    private void apiReturns(Map<String, Object>... rows) {
        when(integrationService.execute(eq("EP"), any(Map.class)))
                .thenReturn(IntegrationResult.ok(Map.of("items", List.of(rows)), "{}"));
    }

    private void sync(Map<String, Object> cfg) {
        thread.syncTable(mapper.convertValue(cfg, TableConfig.class), null, 500);
    }

    private static Map<String, Object> siteCfg() {
        return rec("table", "SYNC_CONTRACT_SITE", "endpoint", "EP",
                "fieldMap", rec("contractId", "CONTRACT_ID", "seq", "SEQ_NO", "siteCode", "SITE_CODE", "siteName", "SITE_NAME"),
                "lookups", List.of(rec("column", "WAREHOUSE_ID", "field", "siteCode", "table", "WAREHOUSE",
                        "codeColumn", "CODE", "idColumn", "WAREHOUSE_ID")),
                "replaceBy", "CONTRACT_ID", "idColumn", "CONTRACT_SITE_ID", "regenerateId", true);
    }

    @Test
    void contract_newIntegrationColumns_mappedByConfig() {
        apiReturns(rec("id", 1, "so", "HD-01", "cccdNgayCap", "2020-05-01", "cccdNoiCap", "Cục CSQLHC",
                "donViNhan", "Công ty A", "diaChiNhan", "Hà Nội", "donViVanChuyen", "Vận tải B", "diaChiVanChuyen", "Hải Phòng",
                "soQd", "112/QĐ-DTNN"));
        sync(rec("table", "SYNC_CONTRACT", "endpoint", "EP",
                "fieldMap", rec("id", "CONTRACT_ID", "so", "CONTRACT_NO", "cccdNgayCap", "REP_ID_ISSUE_DATE",
                        "cccdNoiCap", "REP_ID_ISSUE_PLACE", "donViNhan", "RECEIVER_ORG_NAME", "diaChiNhan", "RECEIVER_ADDRESS",
                        "donViVanChuyen", "CARRIER_NAME", "diaChiVanChuyen", "CARRIER_ADDRESS", "soQd", "DECISION_NO"),
                "keyColumns", List.of("CONTRACT_ID")));

        Map<String, Object> c = jdbc.queryForMap("SELECT * FROM SYNC_CONTRACT WHERE CONTRACT_ID = 1");
        assertThat(c.get("REP_ID_ISSUE_DATE")).isNotNull();
        assertThat(c.get("REP_ID_ISSUE_DATE").toString()).startsWith("2020-05-01");
        assertThat(c.get("REP_ID_ISSUE_PLACE")).isEqualTo("Cục CSQLHC");
        assertThat(c.get("RECEIVER_ORG_NAME")).isEqualTo("Công ty A");
        assertThat(c.get("RECEIVER_ADDRESS")).isEqualTo("Hà Nội");
        assertThat(c.get("CARRIER_NAME")).isEqualTo("Vận tải B");
        assertThat(c.get("CARRIER_ADDRESS")).isEqualTo("Hải Phòng");
        assertThat(c.get("DECISION_NO")).isEqualTo("112/QĐ-DTNN");
    }

    @Test
    void goods_requestedQty_mappedByConfig() {
        apiReturns(rec("id", 5, "contractId", 1, "sl", 100.5, "slYeuCau", 120.25, "dvt", "11"));
        sync(rec("table", "SYNC_CONTRACT_GOODS", "endpoint", "EP",
                "fieldMap", rec("id", "CONTRACT_GOODS_ID", "contractId", "CONTRACT_ID", "sl", "QUANTITY",
                        "slYeuCau", "REQUESTED_QTY", "dvt", "UOM"),
                "keyColumns", List.of("CONTRACT_GOODS_ID")));

        Map<String, Object> g = jdbc.queryForMap("SELECT * FROM SYNC_CONTRACT_GOODS WHERE CONTRACT_GOODS_ID = 5");
        assertThat(((Number) g.get("REQUESTED_QTY")).doubleValue()).isEqualTo(120.25);
        assertThat(((Number) g.get("QUANTITY")).doubleValue()).isEqualTo(100.5);
    }

    @Test
    void sites_manyPerContract_resolveWarehouseByCode_andReplaceOnResync() {
        apiReturns(rec("contractId", 1, "seq", 1, "siteCode", "DK-HN-01", "siteName", "Điểm kho Phúc Lý"),
                rec("contractId", 1, "seq", 2, "siteCode", "DK-HN-02", "siteName", "Điểm kho Đông Anh"),
                rec("contractId", 2, "seq", 1, "siteCode", "DK-HN-02", "siteName", "Điểm kho Đông Anh"));
        sync(siteCfg());

        assertThat(jdbc.queryForList("SELECT WAREHOUSE_ID FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 1 ORDER BY SEQ_NO",
                Long.class)).containsExactly(9L, 10L);
        assertThat(jdbc.queryForObject("SELECT SITE_NAME FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 2", String.class))
                .isEqualTo("Điểm kho Đông Anh");

        // nguồn bỏ điểm kho thứ 2 của HĐ 1 ⇒ đồng bộ lại thay cả danh sách điểm kho của HĐ 1, HĐ 2 không có mặt thì giữ
        apiReturns(rec("contractId", 1, "seq", 1, "siteCode", "DK-HN-01", "siteName", "Điểm kho Phúc Lý"));
        sync(siteCfg());

        assertThat(jdbc.queryForList("SELECT WAREHOUSE_ID FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 1", Long.class))
                .containsExactly(9L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 2", Long.class))
                .isEqualTo(1L);
    }

    /**
     * Mã điểm kho nguồn chưa có trong danh mục kho: tiến trình (luật sẵn có, replaceBy) TỪ CHỐI cả lượt, giữ nguyên dòng
     * cũ — không xoá danh sách điểm kho đang dùng để lọc Số hợp đồng. Muốn giữ dòng chưa khớp (WAREHOUSE_ID NULL) thì
     * đồng bộ không khai lookup rồi khớp mã sau.
     */
    @Test
    void sites_unknownCode_refusesReplace_keepsOldRows() {
        apiReturns(rec("contractId", 3, "seq", 1, "siteCode", "DK-HN-01", "siteName", "Điểm kho Phúc Lý"));
        sync(siteCfg());

        apiReturns(rec("contractId", 3, "seq", 1, "siteCode", "KHONG-CO", "siteName", "Điểm kho lạ"));
        assertThatThrownBy(() -> sync(siteCfg())).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("SYNC_CONTRACT_SITE");

        assertThat(jdbc.queryForList("SELECT WAREHOUSE_ID FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 3", Long.class))
                .containsExactly(9L);
    }

    @Test
    void sites_withoutLookup_keepSourceCodeWithNullWarehouse() {
        apiReturns(rec("contractId", 4, "seq", 1, "siteCode", "KHONG-CO", "siteName", "Điểm kho lạ"));
        Map<String, Object> cfg = siteCfg();
        cfg.remove("lookups");
        sync(cfg);

        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM SYNC_CONTRACT_SITE WHERE CONTRACT_ID = 4");
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get("WAREHOUSE_ID")).isNull();
        assertThat(rows.get(0).get("SITE_CODE")).isEqualTo("KHONG-CO");
    }
}
