package com.fis.feed.service.reader;

import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedFieldDef;
import com.fis.feed.model.FeedKeyQuery;
import com.fis.feed.model.FeedKind;
import com.fis.feed.model.SourceRecord;
import com.fis.feed.schema.ColumnCatalog;
import com.fis.feed.schema.FeedSchemaGuard;
import com.fis.feed.service.FeedRecordBuilder;
import com.fis.feed.service.FeedSourceMetadata;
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

/**
 * Đọc nguồn bằng SQL thật trên H2 (chế độ Oracle): lọc theo loại chứng từ, ép kiểu theo DOC_FIELD_KEY.DATA_TYPE, XREF nối
 * ", ", mảng theo ROW_NO, lọc FILTER_COLUMN bằng bind, tên cột độc hại bị chặn trước khi chạy SQL.
 */
class SourceReadersH2Test {

    private JdbcTemplate jdbc;
    private DocSourceReader docReader;
    private TableSourceReader tableReader;
    private ReportSourceReader reportReader;
    private final FeedRecordBuilder builder = new FeedRecordBuilder();

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;NON_KEYWORDS=VALUE;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        for (String ddl : List.of(
                "CREATE TABLE DOC_HEADER (DOC_HEADER_ID NUMBER PRIMARY KEY, DOC_TYPE_CODE VARCHAR2(30), DOC_NO VARCHAR2(50),"
                        + " DIRECTION VARCHAR2(20), APPROVAL_STATUS VARCHAR2(30), STATUS NUMBER, CREATED_AT TIMESTAMP,"
                        + " UPDATED_AT TIMESTAMP)",
                "CREATE TABLE DOC_ATTR (DOC_ATTR_ID NUMBER, DOC_HEADER_ID NUMBER, FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))",
                "CREATE TABLE DOC_CONTENT (DOC_CONTENT_ID NUMBER, DOC_HEADER_ID NUMBER, FIELD_KEY VARCHAR2(60), CONTENT CLOB)",
                "CREATE TABLE DOC_CROSS_REF (CROSS_REF_ID NUMBER, DOC_HEADER_ID NUMBER, LINK_DOC_NO VARCHAR2(50),"
                        + " LINK_TYPE VARCHAR2(30), SEQ_NO NUMBER)",
                "CREATE TABLE DOC_GRID_ATTR (DOC_GRID_ATTR_ID NUMBER, DOC_HEADER_ID NUMBER, GRID_KEY VARCHAR2(60),"
                        + " ROW_NO NUMBER, FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))",
                "CREATE TABLE DOC_FIELD_KEY (FIELD_KEY VARCHAR2(60), LABEL_VI VARCHAR2(255), DATA_TYPE VARCHAR2(20),"
                        + " STORAGE VARCHAR2(20), LINK_TYPE VARCHAR2(30))",
                "CREATE TABLE STOCK_INVENTORY (STOCK_INVENTORY_ID NUMBER PRIMARY KEY, TOTAL_QTY NUMBER, STATUS NUMBER,"
                        + " CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)",
                "CREATE TABLE REPORT_CONFIG (REPORT_CONFIG_ID NUMBER PRIMARY KEY, CODE VARCHAR2(50))",
                "CREATE TABLE REPORT_INSTANCE (REPORT_INSTANCE_ID NUMBER PRIMARY KEY, REPORT_CONFIG_ID NUMBER,"
                        + " REPORT_CODE VARCHAR2(255), APPROVAL_STATUS VARCHAR2(30), CREATED_AT TIMESTAMP, UPDATED_AT TIMESTAMP)",
                "CREATE TABLE REPORT_INSTANCE_ATTR (REPORT_INSTANCE_ATTR_ID NUMBER, REPORT_INSTANCE_ID NUMBER, ROW_NO NUMBER,"
                        + " FIELD_KEY VARCHAR2(60), VALUE VARCHAR2(2000))")) {
            jdbc.execute(ddl);
        }
        FeedSchemaGuard guard = new FeedSchemaGuard(new H2Catalog(jdbc), new com.fis.feed.config.FeedProperties());
        FeedSourceMetadata metadata = new FeedSourceMetadata(jdbc);
        docReader = new DocSourceReader(jdbc, guard, metadata);
        tableReader = new TableSourceReader(jdbc, guard);
        reportReader = new ReportSourceReader(jdbc, guard);
        seedDocs();
    }

    private void seedDocs() {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (1,'PNK','PNK-001','IMPORT','DaDuyet',1,TIMESTAMP '2026-11-01 08:00:00',"
                + "TIMESTAMP '2026-11-02 10:15:00')");
        jdbc.update("INSERT INTO DOC_HEADER VALUES (2,'PNK','PNK-002','EXPORT','Nhap',0,TIMESTAMP '2026-11-01 08:00:00',NULL)");
        jdbc.update("INSERT INTO DOC_HEADER VALUES (3,'PXK','PXK-001','EXPORT','Nhap',1,TIMESTAMP '2026-11-01 08:00:00',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('docNo','Số phiếu','STRING','HEADER',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('nguoiGiao','Người giao','STRING','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('tongTien','Tổng tiền','NUMBER','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('ngayNhap','Ngày nhập','DATE','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('daKy','Đã ký','BOOLEAN','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('ghiChu','Ghi chú','STRING','CONTENT',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('soHopDong','Số HĐ','STRING','XREF','HOP_DONG')");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('matHang','Mặt hàng','STRING','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('soLuong','Số lượng','NUMBER','ATTR',NULL)");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (1,1,'nguoiGiao','Nguyễn A')");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (2,1,'tongTien','1500000.50')");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (3,1,'ngayNhap','2026-10-30T00:00:00')");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (4,1,'daKy','1')");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (5,1,'khongChon','bi bo')");
        jdbc.update("INSERT INTO DOC_CONTENT VALUES (1,1,'ghiChu','<p>nội dung dài</p>')");
        jdbc.update("INSERT INTO DOC_CROSS_REF VALUES (1,1,'HD-01','HOP_DONG',2)");
        jdbc.update("INSERT INTO DOC_CROSS_REF VALUES (2,1,'HD-02','HOP_DONG',1)");
        jdbc.update("INSERT INTO DOC_CROSS_REF VALUES (3,1,'QD-9','QUYET_DINH',1)");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (1,1,'chiTiet',2,'matHang','88')");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (2,1,'chiTiet',1,'matHang','77')");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (3,1,'chiTiet',1,'soLuong','12')");
        jdbc.update("INSERT INTO DOC_GRID_ATTR VALUES (4,1,'khac',1,'matHang','nope')");
    }

    private static FeedFieldDef f(String grid, String ref, String name, String slot) {
        return new FeedFieldDef(null, grid, ref, name, slot, 1);
    }

    private FeedDefinition docDef(String filterColumn, List<String> filterValues) {
        return new FeedDefinition(1L, FeedKind.DOC, "PNK", filterColumn, filterValues, "pl28_pnk", "QLHDT", "1.0", "main",
                "t", true, List.of(
                f(null, "docNo", "so_phieu", "MAIN"),
                f(null, "nguoiGiao", "nguoi_giao_hang", "DATA"),
                f(null, "tongTien", "tong_tien", "MAIN"),
                f(null, "ngayNhap", "ngay_nhap", "MAIN"),
                f(null, "daKy", "da_ky", "MAIN"),
                f(null, "ghiChu", "ghi_chu", "DATA"),
                f(null, "soHopDong", "so_hop_dong", "MAIN"),
                f("chiTiet", null, "chi_tiet", "GRID"),
                f("chiTiet", "matHang", "mat_hang", "MAIN"),
                f("chiTiet", "soLuong", "so_luong", "DATA")));
    }

    @Test
    void metadataSqlDungSanChayDuocTrenH2() {
        jdbc.execute("CREATE TABLE STOCK_INVENTORY_DETAIL (STOCK_INVENTORY_DETAIL_ID NUMBER PRIMARY KEY, OPENING_QTY NUMBER)");
        jdbc.execute("CREATE TABLE DOC_TYPE (DOC_TYPE_ID NUMBER PRIMARY KEY, DOC_TYPE_CODE VARCHAR2(30))");
        jdbc.execute("CREATE TABLE DOC_TYPE_FIELD (DOC_TYPE_FIELD_ID NUMBER PRIMARY KEY, DOC_TYPE_ID NUMBER,"
                + " FIELD_KEY VARCHAR2(60), GRID_KEY VARCHAR2(60), LABEL VARCHAR2(255), STATUS NUMBER, SORT_ORDER NUMBER)");
        jdbc.update("INSERT INTO STOCK_INVENTORY_DETAIL VALUES (1, 5)");
        jdbc.update("INSERT INTO STOCK_INVENTORY_DETAIL VALUES (2, 6)");
        jdbc.update("INSERT INTO STOCK_INVENTORY_DETAIL VALUES (3, 7)");
        jdbc.update("INSERT INTO DOC_TYPE VALUES (1, 'PNK')");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD VALUES (1, 1, 'docNo', NULL, 'Số phiếu', 1, 1)");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD VALUES (2, 1, 'matHang', 'chiTiet', NULL, 1, 1)");
        jdbc.update("INSERT INTO DOC_TYPE_FIELD VALUES (3, 1, 'tat', NULL, NULL, 0, 2)");
        FeedSourceMetadata metadata = new FeedSourceMetadata(jdbc);

        assertThat(metadata.queryKeys(FeedKeyQuery.OPENING_BALANCE_DETAILS, Map.of(), 2)).containsExactly(1L, 2L);
        assertThat(metadata.queryKeys(FeedKeyQuery.OPENING_BALANCE_DETAILS, Map.of(), 0)).containsExactly(1L); // tối thiểu 1
        assertThat(metadata.docFields("PNK", null)).extracting(FeedSourceMetadata.Item::ref).containsExactly("docNo");
        assertThat(metadata.docFields("PNK", "chiTiet")).extracting(FeedSourceMetadata.Item::ref).containsExactly("matHang");
    }

    @Test
    void docDocDungTheoLoaiVaEpKieu() {
        List<SourceRecord> recs = docReader.read(docDef(null, List.of()), List.of("1", "2", "3", "abc"));

        assertThat(recs).extracting(SourceRecord::key).containsExactly("1", "2"); // 3 là PXK, abc không phải số
        Map<String, Object> msg = builder.build(docDef(null, List.of()), recs.getFirst());
        assertThat(msg).containsEntry("so_phieu", "PNK-001").containsEntry("tong_tien", new java.math.BigDecimal("1500000.5"))
                .containsEntry("ngay_nhap", "2026-10-30").containsEntry("da_ky", true)
                .containsEntry("so_hop_dong", "HD-02, HD-01").containsEntry("trang_thai_nguon", "DaDuyet")
                .containsEntry("da_xoa", false);
        assertThat(msg.get("ngay_cap_nhat_nguon").toString()).startsWith("2026-11-02T10:15:00");
        assertThat(asMap(msg.get("du_lieu"))).containsEntry("nguoi_giao_hang", "Nguyễn A")
                .containsEntry("ghi_chu", "<p>nội dung dài</p>");
        assertThat(msg).doesNotContainKey("khongChon");
        List<?> rows = (List<?>) msg.get("chi_tiet");
        assertThat(rows).hasSize(2); // lưới 'khac' không lẫn vào
        Map<String, Object> row1 = asMap(rows.get(0));
        assertThat(row1).containsEntry("so_dong", 1).containsEntry("mat_hang", "77");
        assertThat(asMap(row1.get("du_lieu"))).containsEntry("so_luong", 12L);
        assertThat(asMap(rows.get(1))).containsEntry("so_dong", 2);
    }

    @Test
    void khoaHeaderCotRongThiLayDocAttr() {
        // config-engine chỉ ghi cột khi entity có map; TOTAL_QTY (HEADER) nằm ở DOC_ATTR, cột NULL (E2E DEV 02/11)
        jdbc.execute("ALTER TABLE DOC_HEADER ADD TOTAL_QTY NUMBER");
        jdbc.update("UPDATE DOC_HEADER SET TOTAL_QTY = 7 WHERE DOC_HEADER_ID = 2");
        jdbc.update("INSERT INTO DOC_FIELD_KEY VALUES ('TOTAL_QTY','Tổng SL','NUMBER','HEADER',NULL)");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (90,1,'TOTAL_QTY','1000')");
        jdbc.update("INSERT INTO DOC_ATTR VALUES (91,2,'TOTAL_QTY','999')");
        FeedDefinition def = new FeedDefinition(1L, FeedKind.DOC, "PNK", null, List.of(), "pl28_pnk", "QLHDT", "1.0", "dwh",
                "t", true, List.of(f(null, "TOTAL_QTY", "tong_so_luong", "MAIN")));

        List<SourceRecord> recs = docReader.read(def, List.of("1", "2"));

        assertThat(builder.build(def, recs.get(0))).containsEntry("tong_so_luong", 1000L);
        assertThat(builder.build(def, recs.get(1))).containsEntry("tong_so_luong", 7L); // cột có giá trị thì cột thắng
    }

    @Test
    void chungTuXoaMemStatus0ThanhDaXoaTrue() {
        SourceRecord doc2 = docReader.read(docDef(null, List.of()), List.of("2")).getFirst();

        assertThat(doc2.deleted()).isTrue();
        assertThat(builder.build(docDef(null, List.of()), doc2)).containsEntry("da_xoa", true);
        // chứng từ không có dòng lưới vẫn gửi mảng rỗng
        assertThat((List<?>) builder.build(docDef(null, List.of()), doc2).get("chi_tiet")).isEmpty();
    }

    @Test
    void filterColumnLocBangBind() {
        List<SourceRecord> recs = docReader.read(docDef("DIRECTION", List.of("EXPORT")), List.of("1", "2"));

        assertThat(recs).extracting(SourceRecord::key).containsExactly("2");
    }

    @Test
    void filterColumnDocHaiBiChanTruocKhiChaySql() {
        FeedDefinition badFilter = docDef("DIRECTION OR 1=1", List.of("x"));
        FeedDefinition badScan = docDef("X;DROP TABLE DOC_HEADER", List.of("x"));
        List<String> ids = List.of("1");
        assertThatThrownBy(() -> docReader.read(badFilter, ids)).isInstanceOf(FeedConfigException.class);
        assertThatThrownBy(() -> docReader.scanKeys(badScan, null, 10)).isInstanceOf(FeedConfigException.class);
        Integer stillThere = jdbc.queryForObject("SELECT COUNT(*) FROM DOC_HEADER", Integer.class);
        assertThat(stillThere).isEqualTo(3);
    }

    @Test
    void giaTriLocLaBindNenKhongTiemDuocSql() {
        FeedDefinition def = docDef("DIRECTION", List.of("EXPORT' OR '1'='1"));

        assertThat(docReader.read(def, List.of("1", "2", "3"))).isEmpty();
    }

    @Test
    void quetKhoaTheoLoTangDan() {
        jdbc.update("INSERT INTO DOC_HEADER VALUES (10,'PNK','a','IMPORT','Nhap',1,NULL,NULL)");
        jdbc.update("INSERT INTO DOC_HEADER VALUES (11,'PNK','b','IMPORT','Nhap',1,NULL,NULL)");
        FeedDefinition def = docDef(null, List.of());

        assertThat(docReader.scanKeys(def, null, 2)).containsExactly("1", "2");
        assertThat(docReader.scanKeys(def, "2", 2)).containsExactly("10", "11");
        assertThat(docReader.scanKeys(def, "11", 2)).isEmpty();
    }

    @Test
    void bangThuongDocTheoKhoaChinhVaCotTheoTen() {
        jdbc.update("INSERT INTO STOCK_INVENTORY VALUES (7, 15.5, 1, TIMESTAMP '2026-11-01 08:00:00', NULL)");
        jdbc.update("INSERT INTO STOCK_INVENTORY VALUES (8, 2, 0, TIMESTAMP '2026-11-01 08:00:00', NULL)");
        FeedDefinition def = new FeedDefinition(2L, FeedKind.TABLE, "STOCK_INVENTORY", null, List.of(), "pl28_ton_kho",
                "QLHDT", "1.0", "main", "t", true, List.of(f(null, "TOTAL_QTY", "so_luong_ton", "MAIN")));

        List<SourceRecord> recs = tableReader.read(def, List.of("7", "8"));

        assertThat(recs).hasSize(2);
        Map<String, Object> m7 = builder.build(def, recs.get(0));
        assertThat(m7).containsEntry("so_luong_ton", new java.math.BigDecimal("15.5")).containsEntry("da_xoa", false)
                .doesNotContainKey("trang_thai_nguon");
        assertThat(builder.build(def, recs.get(1))).containsEntry("so_luong_ton", 2L).containsEntry("da_xoa", true);
        assertThat(tableReader.scanKeys(def, null, 10)).containsExactly("7", "8");
    }

    @Test
    void bangThuongTenBangHoacCotLaBiChan() {
        FeedDefinition badTable = new FeedDefinition(2L, FeedKind.TABLE, "STOCK_INVENTORY;DROP TABLE X", null, List.of(),
                "t", "QLHDT", "1.0", "main", "t", true, List.of());
        FeedDefinition otherTable = new FeedDefinition(2L, FeedKind.TABLE, "USER_PASSWORDS", null, List.of(), "t", "QLHDT",
                "1.0", "main", "t", true, List.of());
        FeedDefinition badCol = new FeedDefinition(2L, FeedKind.TABLE, "STOCK_INVENTORY", null, List.of(), "t", "QLHDT",
                "1.0", "main", "t", true, List.of(f(null, "TOTAL_QTY, (SELECT 1 FROM DUAL)", "x", "MAIN")));

        List<String> ids = List.of("1");
        assertThatThrownBy(() -> tableReader.read(badTable, ids)).isInstanceOf(FeedConfigException.class);
        assertThatThrownBy(() -> tableReader.read(otherTable, ids)).isInstanceOf(FeedConfigException.class);
        assertThatThrownBy(() -> tableReader.read(badCol, ids)).isInstanceOf(FeedConfigException.class);
    }

    @Test
    void baoCaoDocDauVaMangRowsTheoRowNo() {
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (1,'BC01')");
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (2,'BC02')");
        jdbc.update("INSERT INTO REPORT_INSTANCE VALUES (100,1,'BC01-001','DaDuyet',TIMESTAMP '2026-11-01 08:00:00',NULL)");
        jdbc.update("INSERT INTO REPORT_INSTANCE VALUES (101,2,'BC02-001','DaDuyet',NULL,NULL)");
        jdbc.update("INSERT INTO REPORT_INSTANCE_ATTR VALUES (1,100,1,'KHO','K1')");
        jdbc.update("INSERT INTO REPORT_INSTANCE_ATTR VALUES (2,100,1,'SL','10')");
        jdbc.update("INSERT INTO REPORT_INSTANCE_ATTR VALUES (3,100,2,'KHO','K2')");
        jdbc.update("INSERT INTO REPORT_INSTANCE_ATTR VALUES (4,100,2,'BO','x')");
        FeedDefinition def = new FeedDefinition(3L, FeedKind.REPORT, "BC01", null, List.of(), "bc_ton_kho", "KTBQ", "1.0",
                "main", "t", true, List.of(
                f(null, "REPORT_CODE", "ma_bao_cao", "MAIN"),
                f(FeedKind.REPORT_ROWS, null, "so_lieu", "GRID"),
                f(FeedKind.REPORT_ROWS, "KHO", "kho", "MAIN"),
                f(FeedKind.REPORT_ROWS, "SL", "so_luong", "DATA")));

        List<SourceRecord> recs = reportReader.read(def, List.of("100", "101"));

        assertThat(recs).extracting(SourceRecord::key).containsExactly("100"); // 101 thuộc BC02
        Map<String, Object> msg = builder.build(def, recs.getFirst());
        assertThat(msg).containsEntry("ma_bao_cao", "BC01-001").containsEntry("trang_thai_nguon", "DaDuyet");
        List<?> rows = (List<?>) msg.get("so_lieu");
        assertThat(rows).hasSize(2);
        assertThat(asMap(rows.get(0))).containsEntry("kho", "K1");
        assertThat(asMap(asMap(rows.get(0)).get("du_lieu"))).containsEntry("so_luong", "10");
        assertThat(asMap(rows.get(1))).containsEntry("kho", "K2");
        assertThat(reportReader.scanKeys(def, null, 10)).containsExactly("100");
    }

    @SuppressWarnings("unchecked") // ép kiểu cây bản tin (Object → Map) trong test, giống FeedRecordBuilderTest
    private static Map<String, Object> asMap(Object o) {
        return (Map<String, Object>) o;
    }

    /** Catalog thử trên H2 (INFORMATION_SCHEMA), thay USER_TAB_COLUMNS của Oracle. */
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
