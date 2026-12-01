package com.fis.feed.schema;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.model.FeedConfigException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Cổng bảo mật: định danh động chỉ qua khi đúng regex VÀ có trong data dictionary. */
class FeedSchemaGuardTest {

    private final ColumnCatalog catalog = new ColumnCatalog() {
        @Override
        public Map<String, String> columns(String table) {
            if (!"DOC_HEADER".equals(table)) {
                return Map.of();
            }
            Map<String, String> m = new LinkedHashMap<>();
            m.put("DOC_HEADER_ID", "NUMBER");
            m.put("DOC_NO", "VARCHAR2");
            return m;
        }

        @Override
        public Optional<String> primaryKey(String table) {
            return "DOC_HEADER".equals(table) ? Optional.of("DOC_HEADER_ID") : Optional.empty();
        }

        @Override
        public void refresh() {
            // danh mục cột dựng sẵn trong test, không có cache để làm mới
        }
    };
    private final FeedSchemaGuard guard = new FeedSchemaGuard(catalog, new FeedProperties());

    @Test
    void chuanHoaHoaVaChoQuaTenHopLe() {
        assertThat(guard.table(" doc_header ")).isEqualTo("DOC_HEADER");
        assertThat(guard.column("DOC_HEADER", "doc_no")).isEqualTo("DOC_NO");
        assertThat(guard.primaryKey("DOC_HEADER")).isEqualTo("DOC_HEADER_ID");
    }

    @ParameterizedTest
    @ValueSource(strings = {"X;DROP TABLE DOC_HEADER", "DOC_HEADER--", "DOC HEADER", "DOC_HEADER)", "1DOC", "",
            "DOC_HEADER WHERE 1=1", "\"DOC_HEADER\"", "A.B"})
    void tenBangDocHaiBiTuChoi(String name) {
        assertThatThrownBy(() -> guard.table(name)).isInstanceOf(FeedConfigException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"DOC_NO;DELETE FROM X", "DOC_NO OR 1=1", "DOC_NO,PASSWORD", "(SELECT 1 FROM DUAL)"})
    void tenCotDocHaiBiTuChoi(String name) {
        assertThatThrownBy(() -> guard.column("DOC_HEADER", name)).isInstanceOf(FeedConfigException.class);
        assertThat(guard.hasColumn("DOC_HEADER", name)).isFalse();
    }

    @Test
    void tenDungDinhDangNhungKhongCoTrongDictionaryBiChan() {
        assertThatThrownBy(() -> guard.table("USER_PASSWORDS"))
                .isInstanceOf(FeedConfigException.class).hasMessageContaining("table.unknown");
        assertThatThrownBy(() -> guard.column("DOC_HEADER", "SECRET_COL"))
                .isInstanceOf(FeedConfigException.class).hasMessageContaining("column.unknown");
    }

    private final ColumnCatalog sensitive = new ColumnCatalog() {
        @Override
        public Map<String, String> columns(String table) {
            Map<String, String> m = new LinkedHashMap<>();
            m.put("ID", "NUMBER");
            m.put("NAME", "VARCHAR2");
            m.put("CREDENTIAL_ENC", "CLOB");
            m.put("FCM_CREDENTIAL_ENC", "CLOB");
            m.put("USER_PASSWORD", "VARCHAR2");
            m.put("PASSWD", "VARCHAR2");
            m.put("CLIENT_SECRET", "VARCHAR2");
            m.put("ACCESS_TOKEN", "VARCHAR2");
            m.put("PRIVATE_KEY", "VARCHAR2");
            m.put("PWD_SALT", "VARCHAR2");
            m.put("STATUS", "NUMBER");
            m.put("UPDATED_AT", "TIMESTAMP");
            m.put("UPLOADED_AT", "TIMESTAMP");
            return m;
        }

        @Override
        public Optional<String> primaryKey(String table) {
            return Optional.of("ID");
        }

        @Override
        public void refresh() {
            // danh mục cột dựng sẵn trong test, không có cache để làm mới
        }
    };

    @Test
    void s1CotNhayCamBiChanKhongLuuKhongDocKhongLietKe() {
        FeedSchemaGuard g = new FeedSchemaGuard(sensitive, new FeedProperties());

        for (String col : List.of("CREDENTIAL_ENC", "FCM_CREDENTIAL_ENC", "USER_PASSWORD", "PASSWD", "CLIENT_SECRET",
                "ACCESS_TOKEN", "PRIVATE_KEY", "PWD_SALT", "credential_enc")) {
            assertThatThrownBy(() -> g.column("GOODS", col)).isInstanceOf(FeedConfigException.class)
                    .hasMessageContaining("column.sensitive");
            assertThat(g.hasColumn("GOODS", col)).isFalse();
        }
        assertThat(g.columns("GOODS").keySet()).containsExactly("ID", "NAME", "STATUS", "UPDATED_AT", "UPLOADED_AT");
        assertThat(g.column("GOODS", "name")).isEqualTo("NAME");
    }

    @Test
    void s1CotHeThongChiLayCotBangCo() {
        FeedSchemaGuard g = new FeedSchemaGuard(sensitive, new FeedProperties());

        assertThat(g.systemColumns("GOODS")).containsExactly("STATUS", "UPDATED_AT", "UPLOADED_AT");
    }

    @Test
    void s1AllowlistMacDinhDungMuoiSauBang() {
        FeedSchemaGuard g = new FeedSchemaGuard(sensitive, new FeedProperties());

        assertThat(g.allowedTables()).containsExactly("DOCUMENT_FILE", "DOC_REGISTER", "DOC_SIGNATURE", "DOC_TYPE",
                "EQUIPMENT_MAINTENANCE", "GOODS", "GOODS_ATTRIBUTE", "GOODS_CATEGORY", "INSPECTION_ORG", "PRESERVATION_LOG",
                "QUALITY_CRITERIA_ITEM", "STOCK_CARD", "STOCK_INVENTORY", "STOCK_MOVEMENT", "STOCK_SNAPSHOT", "WAREHOUSE");
        assertThat(g.feedTable("goods")).isEqualTo("GOODS");
        for (String bad : List.of("ITG_ENDPOINT", "NTF_CLIENT_APP", "SYNC_USER", "FEED_CONFIG", "DATA_PERMISSION_RULE",
                "AUDIT_CONFIG", "WAREHOUSE_PERMISSION", "AP_DOMAIN")) {
            assertThatThrownBy(() -> g.feedTable(bad)).isInstanceOf(FeedConfigException.class)
                    .hasMessageContaining("table.notAllowed");
        }
        assertThat(g.isAllowedTable("Goods")).isTrue();
        assertThat(g.isAllowedTable("ITG_ENDPOINT")).isFalse();
    }

    @Test
    void s1AllowlistDoYmlGhiDe() {
        FeedProperties p = new FeedProperties();
        p.setAllowedTables(List.of("goods"));
        FeedSchemaGuard g = new FeedSchemaGuard(sensitive, p);

        assertThat(g.feedTable("GOODS")).isEqualTo("GOODS");
        assertThatThrownBy(() -> g.feedTable("WAREHOUSE")).isInstanceOf(FeedConfigException.class);
    }

    @Test
    void bangKhongCoKhoaChinhMotCotBiTuChoi() {
        ColumnCatalog noPk = new ColumnCatalog() {
            @Override
            public Map<String, String> columns(String table) {
                return Map.of("A", "NUMBER");
            }

            @Override
            public Optional<String> primaryKey(String table) {
                return Optional.empty();
            }

            @Override
            public void refresh() {
                // danh mục cột dựng sẵn trong test, không có cache để làm mới
            }
        };
        FeedSchemaGuard noPkGuard = new FeedSchemaGuard(noPk, new FeedProperties());
        assertThatThrownBy(() -> noPkGuard.primaryKey("T"))
                .isInstanceOf(FeedConfigException.class);
    }
}
