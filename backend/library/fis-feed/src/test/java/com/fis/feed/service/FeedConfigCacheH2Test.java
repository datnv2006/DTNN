package com.fis.feed.service;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedDefinition;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Nạp cấu hình bằng SQL thật: cột NUMBER(4)/NUMBER(1) như DDL Oracle trả {@code BigDecimal}, không phải Integer —
 * E2E DEV 02/11 cast {@code (Integer) getObject} làm cache coi như chưa có cấu hình nào và preview 500.
 */
class FeedConfigCacheH2Test {

    private FeedConfigCache cache;

    @BeforeEach
    void setUp() {
        DriverManagerDataSource ds = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=Oracle;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE FEED_CONFIG (FEED_CONFIG_ID NUMBER PRIMARY KEY, SOURCE_KIND VARCHAR2(20),"
                + " SOURCE_REF VARCHAR2(100), FILTER_COLUMN VARCHAR2(60), FILTER_VALUES VARCHAR2(500),"
                + " TARGET_TABLE VARCHAR2(100), SOURCE_CODE VARCHAR2(30), SCHEMA_VERSION VARCHAR2(20),"
                + " CONNECTION_NAME VARCHAR2(50), TOPIC VARCHAR2(249), STATUS NUMBER(1), KEY_STYLE VARCHAR2(10))");
        jdbc.execute("CREATE TABLE FEED_FIELD (FEED_FIELD_ID NUMBER PRIMARY KEY, FEED_CONFIG_ID NUMBER,"
                + " GRID_KEY VARCHAR2(60), SOURCE_REF VARCHAR2(100), TARGET_NAME VARCHAR2(100),"
                + " TARGET_SLOT VARCHAR2(10), SORT_ORDER NUMBER(4))");
        jdbc.update("INSERT INTO FEED_CONFIG VALUES (1,'DOC','PNK','DIRECTION','IMPORT','pnk','QLHDT','1.0','main',"
                + "'dtnn.dwh.pnk',1,'CAMEL')");
        jdbc.update("INSERT INTO FEED_CONFIG VALUES (2,'DOC','PXK',NULL,NULL,'pxk','QLHDT','1.0','main','dtnn.dwh.pxk',0,'SNAKE')");
        jdbc.update("INSERT INTO FEED_FIELD VALUES (10,1,NULL,'DOC_NO','so_phieu','MAIN',2)");
        jdbc.update("INSERT INTO FEED_FIELD VALUES (11,1,NULL,'NOTE','ghi_chu','DATA',NULL)");
        jdbc.update("INSERT INTO FEED_FIELD VALUES (12,1,'GOODS',NULL,'chi_tiet','GRID',1)");
        jdbc.update("INSERT INTO FEED_CONFIG VALUES (3,'TABLE','ITG_ENDPOINT',NULL,NULL,'bi_mat','X','1.0','dwh','dtnn.dwh.bi_mat',1,'SNAKE')");
        jdbc.update("INSERT INTO FEED_CONFIG VALUES (4,'TABLE','WAREHOUSE',NULL,NULL,'kho','X','1.0','dwh','dtnn.dwh.kho',1,'SNAKE')");
        jdbc.execute("CREATE TABLE REPORT_CONFIG (REPORT_CONFIG_ID NUMBER PRIMARY KEY, CODE VARCHAR2(50))");
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (7,'BC01')");
        jdbc.update("INSERT INTO REPORT_CONFIG VALUES (8,'KHONG_CAU_HINH')");
        jdbc.update("INSERT INTO FEED_CONFIG VALUES (5,'REPORT','BC01',NULL,NULL,'bc01','KTBQ','1.0','dwh','dtnn.dwh.bc01',1,'SNAKE')");
        cache = new FeedConfigCache(jdbc, new FeedProperties());
    }

    @Test
    void numberColumnsFromOracleDdlAreReadWithoutClassCast() {
        FeedDefinition def = cache.load(1L).orElseThrow();

        // Vị trí NULL khi ORDER BY tuỳ CSDL ⇒ so theo tên, không so thứ tự
        assertThat(def.fields()).extracting(f -> f.targetName() + "=" + f.sortOrder())
                .containsExactlyInAnyOrder("chi_tiet=1", "so_phieu=2", "ghi_chu=null");
    }

    @Test
    void keyStyleDuocNapTuCotMoi() {
        assertThat(cache.load(1L).orElseThrow().keyStyle()).isEqualTo("CAMEL");
        assertThat(cache.load(2L).orElseThrow().keyStyle()).isEqualTo("SNAKE");
    }

    @Test
    void activeSnapshotKeepsOnlyEnabledConfigs() {
        assertThat(cache.forKind("DOC")).extracting(FeedDefinition::sourceRef).containsExactly("PNK");
        assertThat(cache.load(2L)).isPresent();
    }

    @Test
    void s1CauHinhTableNgoaiAllowlistBiBoQuaKhiDocDuLieuSuaTayTrongDb() {
        // FEED_CONFIG sửa SQL tay được: cấu hình TABLE ITG_ENDPOINT đang STATUS=1 nhưng KHÔNG vào snapshot đang chạy
        assertThat(cache.forKind("TABLE")).extracting(FeedDefinition::sourceRef).containsExactly("WAREHOUSE");
        assertThat(cache.hasTable("ITG_ENDPOINT")).isFalse();
        assertThat(cache.hasTable("WAREHOUSE")).isTrue();
    }

    @Test
    void n5MaReportConfigNapCungSnapshotChiChoBaoCaoCoCauHinh() {
        assertThat(cache.reportCodeById(7L)).contains("BC01");
        assertThat(cache.reportCodeById(8L)).isEmpty(); // báo cáo không có cấu hình feed thì không cần nạp
        assertThat(cache.reportCodeById(99L)).isEmpty();
    }
}
