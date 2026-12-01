package com.fis.feed.service.reader;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.schema.ColumnCatalog;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedRecordBuilder;
import com.fis.feed.service.FeedSourceMetadata;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DelegatingDataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Đợt sửa bảo mật trên SQL thật (H2 chế độ Oracle): S1 allowlist + cột nhạy cảm + bỏ SELECT *, C4 quét khoá VARCHAR,
 * giá trị hằng, ngày cập nhật dự phòng UPLOADED_AT.
 */
class SourceReadersHardeningH2Test {

    private final List<String> sqls = new ArrayList<>();
    private JdbcTemplate jdbc;
    private TableSourceReader tableReader;
    private DocSourceReader docReader;
    private ReportSourceReader reportReader;
    private final FeedRecordBuilder builder = new FeedRecordBuilder();

    @BeforeEach
    void setUp() {
        DriverManagerDataSource raw = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1", "sa", "");
        DelegatingDataSource capturing = new DelegatingDataSource(raw) {
            @Override
            public Connection getConnection() throws java.sql.SQLException {
                Connection c = super.getConnection();
                return (Connection) Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{Connection.class},
                        (proxy, method, args) -> {
                            if (method.getName().equals("prepareStatement") && args != null && args[0] instanceof String s) {
                                sqls.add(s);
                            }
                            try {
                                return method.invoke(c, args);
                            } catch (java.lang.reflect.InvocationTargetException e) {
                                throw e.getCause();
                            }
                        });
            }
        };
        jdbc = new JdbcTemplate(capturing);
        for (String ddl : List.of(
                "CREATE TABLE GOODS (GOODS_ID VARCHAR2(30) PRIMARY KEY, NAME VARCHAR2(100), API_TOKEN VARCHAR2(100),"
                        + " NOTE CLOB, STATUS NUMBER, CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)",
                "CREATE TABLE DOCUMENT_FILE (DOCUMENT_FILE_ID NUMBER PRIMARY KEY, FILE_NAME VARCHAR2(100),"
                        + " UPLOADED_AT TIMESTAMP, CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)",
                "CREATE TABLE ITG_ENDPOINT (ITG_ENDPOINT_ID NUMBER PRIMARY KEY, CODE VARCHAR2(50), CREDENTIAL_ENC VARCHAR2(200))",
                "CREATE TABLE DOC_HEADER (DOC_HEADER_ID NUMBER PRIMARY KEY, DOC_TYPE_CODE VARCHAR2(30), DOC_NO VARCHAR2(50),"
                        + " EXT_SIGN_SECRET VARCHAR2(50), APPROVAL_STATUS VARCHAR2(30), STATUS NUMBER,"
                        + " CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)",
                "CREATE TABLE DOC_ATTR (DOC_ATTR_ID NUMBER, DOC_HEADER_ID NUMBER, FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))",
                "CREATE TABLE DOC_CONTENT (DOC_CONTENT_ID NUMBER, DOC_HEADER_ID NUMBER, FIELD_KEY VARCHAR2(60), CONTENT CLOB)",
                "CREATE TABLE DOC_CROSS_REF (CROSS_REF_ID NUMBER, DOC_HEADER_ID NUMBER, LINK_DOC_NO VARCHAR2(50),"
                        + " LINK_TYPE VARCHAR2(30), SEQ_NO NUMBER)",
                "CREATE TABLE DOC_GRID_ATTR (DOC_GRID_ATTR_ID NUMBER, DOC_HEADER_ID NUMBER, GRID_KEY VARCHAR2(60),"
                        + " ROW_NO NUMBER, FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))",
                "CREATE TABLE DOC_FIELD_KEY (FIELD_KEY VARCHAR2(60), LABEL_VI VARCHAR2(255), DATA_TYPE VARCHAR2(20),"
                        + " STORAGE VARCHAR2(20), LINK_TYPE VARCHAR2(30))",
                "CREATE TABLE REPORT_CONFIG (REPORT_CONFIG_ID NUMBER PRIMARY KEY, CODE VARCHAR2(50))",
                "CREATE TABLE REPORT_INSTANCE (REPORT_INSTANCE_ID NUMBER PRIMARY KEY, REPORT_CONFIG_ID NUMBER,"
                        + " REPORT_CODE VARCHAR2(255), PARAM_JSON CLOB, APPROVAL_STATUS VARCHAR2(30), CREATED_AT TIMESTAMP,"
                        + " UPDATED_AT TIMESTAMP)",
                "CREATE TABLE REPORT_INSTANCE_ATTR (REPORT_INSTANCE_ATTR_ID NUMBER, REPORT_INSTANCE_ID NUMBER, ROW_NO NUMBER,"
                        + " FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))")) {
            jdbc.execute(ddl);
        }
        FeedSchemaGuard guard = new FeedSchemaGuard(new H2Catalog(jdbc), new FeedProperties());
        FeedSourceMetadata metadata = new FeedSourceMetadata(jdbc);
        tableReader = new TableSourceReader(jdbc, guard);
        docReader = new DocSourceReader(jdbc, guard, metadata);
        reportReader = new ReportSourceReader(jdbc, guard);
    }

    private static FeedFieldDef f(String grid, String ref, String name, String slot) {
        return new FeedFieldDef(null, grid, ref, name, slot, 1);
    }

    private FeedDefinition table(String ref, String filterColumn, List<String> values, FeedFieldDef... fields) {
        return new FeedDefinition(1L, FeedKind.TABLE, ref, filterColumn, values, "t_" + ref.toLowerCase(), "QLHDT", "1.0",
                "dwh", "dtnn.dwh.t", true, List.of(fields));
    }

    // ------------------------------------------------------------ S1

    @Test
    void s1TableTroToItgEndpointBiChanKhiDocKhongChayCauSqlNao() {
        jdbc.update("INSERT INTO ITG_ENDPOINT VALUES (1, 'EP', 'ENC(bi-mat)')");
        FeedDefinition attack = table("ITG_ENDPOINT", null, List.of(), f(null, "CREDENTIAL_ENC", "secret", "MAIN"));
        sqls.clear();

        List<String> ids = List.of("1");
        assertThatThrownBy(() -> tableReader.read(attack, ids)).isInstanceOf(FeedConfigException.class)
                .hasMessageContaining("table.notAllowed");
        assertThatThrownBy(() -> tableReader.scanKeys(attack, null, 10)).isInstanceOf(FeedConfigException.class);
        assertThat(sqls).noneMatch(s -> s.contains("ITG_ENDPOINT") || s.contains("CREDENTIAL_ENC"));
    }

    @Test
    void s1CotNhayCamTrenBangDuocPhepBiChanKhiDoc() {
        jdbc.update("INSERT INTO GOODS VALUES ('G1', 'Gạo', 'tok-123', 'x', 1, NULL, NULL)");
        FeedDefinition attack = table("GOODS", null, List.of(), f(null, "API_TOKEN", "t", "MAIN"));

        List<String> ids = List.of("G1");
        assertThatThrownBy(() -> tableReader.read(attack, ids)).isInstanceOf(FeedConfigException.class)
                .hasMessageContaining("column.sensitive");
    }

    @Test
    void s1CotNhayCamLamBoLocBiChan() {
        FeedDefinition attack = table("GOODS", "API_TOKEN", List.of("tok"), f(null, "NAME", "ten", "MAIN"));

        List<String> ids = List.of("G1");
        assertThatThrownBy(() -> tableReader.read(attack, ids)).isInstanceOf(FeedConfigException.class);
        assertThatThrownBy(() -> tableReader.scanKeys(attack, null, 5)).isInstanceOf(FeedConfigException.class);
    }

    @Test
    void s1CotNhayCamCuaDocHeaderKhongDocDuocQuaTruongHeader() {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (1,'PNK','PNK-1','HMAC-KEY','Nhap',1,NULL,NULL)");
        FeedDefinition def = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pnk", "QLHDT", "1.0", "dwh",
                "dtnn.dwh.pnk", true, List.of(f(null, "EXT_SIGN_SECRET", "khoa", "MAIN"), f(null, "DOC_NO", "so", "MAIN")));

        Map<String, Object> msg = builder.build(def, docReader.read(def, List.of("1")).getFirst());

        assertThat(msg).containsEntry("so", "PNK-1");
        assertThat(msg.get("khoa")).isNull();            // cột nhạy cảm bị bỏ, không lộ
        assertThat(msg.toString()).doesNotContain("HMAC-KEY");
    }

    @Test
    void s1BoSelectSaoChiChonCotDaCauHinhVaCotHeThong() {
        jdbc.update("INSERT INTO GOODS VALUES ('G1', 'Gạo', 'tok-123', 'clob lớn', 1, NULL, NULL)");
        FeedDefinition def = table("GOODS", null, List.of(), f(null, "NAME", "ten", "MAIN"));
        sqls.clear();

        List<SourceRecord> recs = tableReader.read(def, List.of("G1"));

        assertThat(recs).hasSize(1);
        String select = sqls.stream().filter(s -> s.contains("FROM GOODS")).findFirst().orElseThrow();
        assertThat(select).doesNotContain("*").doesNotContain("API_TOKEN").doesNotContain("NOTE")
                .contains("GOODS_ID").contains("NAME").contains("STATUS").contains("UPDATED_AT");
    }

    @Test
    void s1DocVaReportCungKhongSelectSao() {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (1,'PNK','PNK-1','k','Nhap',1,NULL,NULL)");
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (1,'BC01')");
        jdbc.update("INSERT INTO REPORT_INSTANCE VALUES (9,1,'BC01-1','{\"x\":1}','DaDuyet',NULL,NULL)");
        FeedDefinition doc = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pnk", "QLHDT", "1.0", "dwh", "t",
                true, List.of(f(null, "DOC_NO", "so", "MAIN")));
        FeedDefinition rep = new FeedDefinition(2L, FeedKind.REPORT, "BC01", null, List.of(), "bc", "KTBQ", "1.0", "dwh", "t",
                true, List.of(f(null, "REPORT_CODE", "ma", "MAIN")));
        sqls.clear();

        docReader.read(doc, List.of("1"));
        reportReader.read(rep, List.of("9"));

        assertThat(sqls.stream().filter(s -> s.contains("FROM DOC_HEADER") || s.contains("FROM REPORT_INSTANCE")))
                .hasSize(2).noneMatch(s -> s.contains("*") || s.contains("PARAM_JSON") || s.contains("EXT_SIGN_SECRET"));
    }

    // ------------------------------------------------------------ C4

    @Test
    void c4QuetKhoaVarcharLoDauKhongBiMatVaPhanTrangDung() {
        for (String id : List.of("G1", "G2", "G3")) {
            jdbc.update("INSERT INTO GOODS VALUES (?, 'n', NULL, NULL, 1, NULL, NULL)", id);
        }
        FeedDefinition def = table("GOODS", null, List.of(), f(null, "NAME", "ten", "MAIN"));

        assertThat(tableReader.scanKeys(def, null, 2)).containsExactly("G1", "G2");   // trước sửa: 0 dòng (pk > '' = NULL)
        assertThat(tableReader.scanKeys(def, "G2", 2)).containsExactly("G3");
        assertThat(tableReader.scanKeys(def, "G3", 2)).isEmpty();
    }

    // ------------------------------------------------------------ hằng

    @Test
    void hangSoKhongDocDbVaKhongBiGuardChanOMoiKind() {
        jdbc.update("INSERT INTO GOODS VALUES ('G1', 'Gạo', NULL, NULL, 1, NULL, NULL)");
        FeedDefinition t = table("GOODS", null, List.of(), f(null, "NAME", "ten", "MAIN"), f(null, "=QLHDT", "nguon", "DATA"));
        jdbc.update("INSERT INTO DOC_HEADER VALUES (1,'PNK','PNK-1','k','Nhap',1,NULL,NULL)");
        FeedDefinition d = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pnk", "QLHDT", "1.0", "dwh", "t", true,
                List.of(f(null, "=Cố định", "loai", "MAIN"), f("g", null, "dong", "GRID"), f("g", "=const-dong", "c", "MAIN")));
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (1,'BC01')");
        jdbc.update("INSERT INTO REPORT_INSTANCE VALUES (9,1,'BC01-1',NULL,'DaDuyet',NULL,NULL)");
        jdbc.update("INSERT INTO REPORT_INSTANCE_ATTR VALUES (1,9,1,'KHO','K1')");
        FeedDefinition r = new FeedDefinition(2L, FeedKind.REPORT, "BC01", null, List.of(), "bc", "KTBQ", "1.0", "dwh", "t",
                true, List.of(f(null, "=BC", "loai", "DATA"), f("ROWS", null, "so_lieu", "GRID"),
                f("ROWS", "KHO", "kho", "MAIN"), f("ROWS", "=hang", "hang", "DATA")));

        Map<String, Object> mt = builder.build(t, tableReader.read(t, List.of("G1")).getFirst());
        Map<String, Object> md = builder.build(d, docReader.read(d, List.of("1")).getFirst());
        Map<String, Object> mr = builder.build(r, reportReader.read(r, List.of("9")).getFirst());

        assertThat(mt).containsEntry("ten", "Gạo");
        assertThat(asMap(mt.get("du_lieu"))).containsEntry("nguon", "QLHDT");
        assertThat(md).containsEntry("loai", "Cố định");
        assertThat(asMap(mr.get("du_lieu"))).containsEntry("loai", "BC");
        Map<String, Object> row = asMap(((List<?>) mr.get("so_lieu")).getFirst());
        assertThat(row).containsEntry("kho", "K1");
        assertThat(asMap(row.get("du_lieu"))).containsEntry("hang", "hang");
    }

    // ------------------------------------------------------------ ngày cập nhật

    @Test
    void ngayCapNhatLayUpdatedRoiCreatedRoiUploaded() {
        jdbc.update("INSERT INTO DOCUMENT_FILE VALUES (1, 'a', TIMESTAMP '2026-01-03 10:00:00', NULL, NULL)");
        jdbc.update("INSERT INTO DOCUMENT_FILE VALUES (2, 'b', TIMESTAMP '2026-01-03 10:00:00', TIMESTAMP '2026-01-02 09:00:00', NULL)");
        jdbc.update("INSERT INTO DOCUMENT_FILE VALUES (3, 'c', TIMESTAMP '2026-01-03 10:00:00', TIMESTAMP '2026-01-02 09:00:00',"
                + " TIMESTAMP '2026-01-01 08:00:00')");
        FeedDefinition def = table("DOCUMENT_FILE", null, List.of(), f(null, "FILE_NAME", "ten", "MAIN"));

        List<SourceRecord> recs = tableReader.read(def, List.of("1", "2", "3"));

        assertThat(builder.build(def, recs.get(0)).get("ngay_cap_nhat_nguon").toString()).startsWith("2026-01-03T10:00:00");
        assertThat(builder.build(def, recs.get(1)).get("ngay_cap_nhat_nguon").toString()).startsWith("2026-01-02T09:00:00");
        assertThat(builder.build(def, recs.get(2)).get("ngay_cap_nhat_nguon").toString()).startsWith("2026-01-01T08:00:00");
    }

    @SuppressWarnings("unchecked") // ép kiểu cây bản tin (Object → Map) trong test, giống FeedRecordBuilderTest
    private static Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    private static final class H2Catalog implements ColumnCatalog {
        private final JdbcTemplate jdbc;

        H2Catalog(JdbcTemplate jdbc) {
            this.jdbc = jdbc;
        }

        @Override
        public Map<String, String> columns(String table) {
            Map<String, String> cols = new LinkedHashMap<>();
            jdbc.query("SELECT COLUMN_NAME, DATA_TYPE FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_NAME = ?"
                    + " ORDER BY ORDINAL_POSITION", rs -> {
                String type = rs.getString(2);
                cols.put(rs.getString(1), type.startsWith("NUMERIC") || type.startsWith("DECFLOAT") ? "NUMBER" : type);
            }, table);
            return cols;
        }

        @Override
        public Optional<String> primaryKey(String table) {
            List<String> pk = jdbc.queryForList("SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.INDEX_COLUMNS ic"
                    + " JOIN INFORMATION_SCHEMA.INDEXES i ON i.INDEX_NAME = ic.INDEX_NAME AND i.TABLE_NAME = ic.TABLE_NAME"
                    + " WHERE ic.TABLE_NAME = ? AND i.INDEX_TYPE_NAME = 'PRIMARY KEY'", String.class, table);
            return pk.size() == 1 ? Optional.of(pk.getFirst()) : Optional.empty();
        }

        @Override
        public void refresh() {
            // danh mục cột đọc thẳng INFORMATION_SCHEMA mỗi lần, không có cache để làm mới
        }
    }
}
