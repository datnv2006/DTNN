package com.fis.feed.service;

import com.fis.feed.config.FeedProperties;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedFieldDto;
import com.fis.feed.entity.FeedConfig;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.repository.FeedConfigRepository;
import com.fis.feed.schema.ColumnCatalog;
import com.fis.feed.schema.FeedSchemaGuard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FeedConfigValidatorTest {

    private final FeedConfigRepository repository = mock(FeedConfigRepository.class);
    private final FeedSourceMetadata metadata = mock(FeedSourceMetadata.class);
    private final FeedProperties properties = new FeedProperties();
    private FeedConfigValidator validator;

    @BeforeEach
    void setUp() {
        ColumnCatalog catalog = new ColumnCatalog() {
            @Override
            public Map<String, String> columns(String table) {
                Map<String, String> m = new LinkedHashMap<>();
                switch (table) {
                    case "DOC_HEADER" -> {
                        m.put("DOC_HEADER_ID", "NUMBER");
                        m.put("DOC_NO", "VARCHAR2");
                        m.put("DIRECTION", "VARCHAR2");
                    }
                    case "REPORT_INSTANCE" -> m.put("REPORT_INSTANCE_ID", "NUMBER");
                    default -> {
                        // bảng khác: danh mục cột rỗng
                    }
                }
                return m;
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
        validator = new FeedConfigValidator(repository, new FeedSchemaGuard(catalog, properties), metadata, properties);
        when(metadata.docTypeExists("PNK")).thenReturn(true);
        when(metadata.docGrids("PNK")).thenReturn(List.of(new FeedSourceMetadata.Item("chiTiet", "Chi tiết")));
        when(metadata.fieldKeys(any())).thenAnswer(inv -> {
            Map<String, FeedSourceMetadata.FieldKeyMeta> m = new LinkedHashMap<>();
            for (Object k : (Iterable<?>) inv.getArgument(0)) {
                if (!"khongCoKey".equals(k)) {
                    m.put((String) k, new FeedSourceMetadata.FieldKeyMeta((String) k, "L", "STRING", "ATTR", null));
                }
            }
            return m;
        });
        when(repository.findBySourceKindAndSourceRefAndTargetTable(anyString(), anyString(), anyString()))
                .thenReturn(Optional.empty());
    }

    private static FeedFieldDto field(String grid, String ref, String name, String slot) {
        return new FeedFieldDto(grid, ref, name, slot, null);
    }

    private FeedConfigDto valid() {
        FeedConfigDto d = new FeedConfigDto();
        d.setSourceKind("DOC");
        d.setSourceRef("PNK");
        d.setTargetTable("pl28_phieu_nhap_kho");
        d.setSourceCode("QLHDT");
        d.setKeyStyle("SNAKE"); // hồi quy: các ca cũ chạy với kiểu SNAKE tường minh
        List<FeedFieldDto> fields = new ArrayList<>();
        fields.add(field(null, "soPhieu", "so_phieu", "MAIN"));
        fields.add(field("chiTiet", null, "chi_tiet", "GRID"));
        fields.add(field("chiTiet", "matHang", "mat_hang", "MAIN"));
        d.setFields(fields);
        return d;
    }

    private void assertRejected(FeedConfigDto d, String keyFragment) {
        assertThatThrownBy(() -> validator.validate(d, null)).isInstanceOf(FeedConfigException.class)
                .hasMessageContaining(keyFragment);
    }

    @Test
    void cauHinhHopLeDuocChuanHoaMacDinh() {
        FeedConfigDto d = valid();
        validator.validate(d, null);

        assertThat(d.getTopic()).isEqualTo("dtnn.dwh.pl28_phieu_nhap_kho");
        assertThat(d.getConnectionName()).isEqualTo("dwh");
        assertThat(d.getSchemaVersion()).isEqualTo("1.0");
        assertThat(d.getStatus()).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(strings = {"có dấu cách", "topic/xau", "a;b"})
    void topicSaiBiTuChoi(String topic) {
        FeedConfigDto d = valid();
        d.setTopic(topic);
        assertRejected(d, "topic.invalid");
    }

    @Test
    void topicQua249KyTuBiTuChoi() {
        FeedConfigDto d = valid();
        d.setTopic("x".repeat(250));
        assertRejected(d, "topic.invalid");
    }

    @Test
    void tenTruongTrungCungMucBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "soPhieu2", "so_phieu", "DATA"));
        assertRejected(d, "field.duplicate");
    }

    @Test
    void tenMangTrungTenTruongVungDauBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "x", "chi_tiet", "MAIN"));
        assertRejected(d, "nameCollision");
    }

    @ParameterizedTest
    @ValueSource(strings = {"X;DROP", "Hoa", "1abc", "du_lieu", "so_dong", "bang", "ma_nguon", "khoa_nguon", "phien_ban",
            "ngay_cap_nhat_nguon", "da_xoa", "trang_thai_nguon", "a-b", ""})
    void tenTruongDocHaiHoacTrungTenCoDinhBiTuChoi(String name) {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "k", name, "MAIN"));
        assertRejected(d, "targetName.invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"bang", "ma_nguon", "khoa_nguon", "phien_ban", "ngay_cap_nhat_nguon", "da_xoa",
            "trang_thai_nguon", "du_lieu", "so_dong"})
    void tenMangKhongDuocTrungKhoaCoDinhCuaBanTin(String name) {
        FeedConfigDto d = valid();
        d.getFields().set(1, field("chiTiet", null, name, "GRID"));
        assertRejected(d, "targetName.invalid");
    }

    @Test
    void filterColumnKhongTonTaiBiTuChoi() {
        FeedConfigDto d = valid();
        d.setFilterColumn("KHONG_CO");
        d.setFilterValues("EXPORT");
        assertRejected(d, "column.unknown");
    }

    @ParameterizedTest
    @ValueSource(strings = {"X;DROP TABLE DOC_HEADER", "DIRECTION OR 1=1", "DIRECTION--"})
    void filterColumnDocHaiBiTuChoi(String col) {
        FeedConfigDto d = valid();
        d.setFilterColumn(col);
        d.setFilterValues("EXPORT");
        assertRejected(d, "identifier.invalid");
    }

    @Test
    void filterCotKhongKemGiaTriBiTuChoi() {
        FeedConfigDto d = valid();
        d.setFilterColumn("DIRECTION");
        assertRejected(d, "filter.incomplete");
    }

    @Test
    void filterHopLeDuocChuanHoa() {
        FeedConfigDto d = valid();
        d.setFilterColumn("direction");
        d.setFilterValues(" EXPORT , IMPORT ,EXPORT");
        validator.validate(d, null);

        assertThat(d.getFilterColumn()).isEqualTo("DIRECTION");
        assertThat(d.getFilterValues()).isEqualTo("EXPORT,IMPORT");
    }

    @Test
    void tenBangThuongLaKhongCoTrongDictionaryBiTuChoi() {
        FeedConfigDto d = valid();
        d.setSourceKind("TABLE");
        d.setSourceRef("X;DROP TABLE Y");
        assertRejected(d, "identifier.invalid");
        d.setSourceRef("BANG_LA");
        assertRejected(d, "table.notAllowed"); // ngoài allowlist bị chặn trước cả khi dò dictionary
    }

    @Test
    void loaiChungTuKhongTonTaiBiTuChoi() {
        FeedConfigDto d = valid();
        d.setSourceRef("ZZZ");
        assertRejected(d, "docType.unknown");
    }

    @Test
    void trungKhoaDuyNhatBiTuChoiNhungTuSuaChinhMinhThiKhong() {
        FeedConfig existing = FeedConfig.builder().id(5L).build();
        when(repository.findBySourceKindAndSourceRefAndTargetTable("DOC", "PNK", "pl28_phieu_nhap_kho"))
                .thenReturn(Optional.of(existing));
        assertRejected(valid(), "duplicate");
        assertThatCode(() -> validator.validate(valid(), 5L)).doesNotThrowAnyException();
    }

    @Test
    void lopKhongCoThatBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().set(1, field("khongCoLuoi", null, "chi_tiet", "GRID"));
        assertRejected(d, "grid.unknown");
    }

    @Test
    void truongLuoiKhongCoDongGridKhaiTenMangBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().add(field("chiTiet2", "k", "k2", "MAIN"));
        assertRejected(d, "grid.missingDef");
    }

    @Test
    void gridPhaiCoGridKeyVaKhongCoSourceRef() {
        FeedConfigDto d = valid();
        d.getFields().set(1, field(null, null, "chi_tiet", "GRID"));
        assertRejected(d, "grid.shape");
    }

    @Test
    void truongKhongCoTrongDocFieldKeyHoacCotHeaderBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "khongCoKey", "abc", "MAIN"));
        assertRejected(d, "field.unknown");
    }

    @Test
    void cotDocHeaderThuongDuocChapNhanKhiKhongCoTrongFieldKey() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "khongCoKey", "abc", "MAIN"));
        // DOC_NO là cột DOC_HEADER nhưng tên ở FEED_FIELD.SOURCE_REF phải khớp: dùng DOC_NO
        d.getFields().set(d.getFields().size() - 1, field(null, "DOC_NO", "so_chung_tu", "MAIN"));
        assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
    }

    @Test
    void slotKhongHopLeBiTuChoi() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "k", "kk", "KHAC"));
        assertRejected(d, "slot.invalid");
    }

    @Test
    void sourceKindSaiBiTuChoi() {
        FeedConfigDto d = valid();
        d.setSourceKind("SQL");
        assertRejected(d, "sourceKind.invalid");
    }

    // ---------------------------------------------------------------- §9 kiểu tên khoá

    @Test
    void keyStyleMacDinhEnCamelVaChapNhanCamelKhongPhanBietHoaThuong() {
        FeedConfigDto d = valid();
        d.setKeyStyle(null);
        validator.validate(d, null);
        assertThat(d.getKeyStyle()).isEqualTo("EN_CAMEL");

        FeedConfigDto blank = valid();
        blank.setKeyStyle("  ");
        validator.validate(blank, null);
        assertThat(blank.getKeyStyle()).isEqualTo("EN_CAMEL");

        FeedConfigDto en = valid();
        en.setKeyStyle("en_camel");
        validator.validate(en, null);
        assertThat(en.getKeyStyle()).isEqualTo("EN_CAMEL");

        FeedConfigDto c = valid();
        c.setKeyStyle(" camel ");
        validator.validate(c, null);
        assertThat(c.getKeyStyle()).isEqualTo("CAMEL");
    }

    @ParameterizedTest
    @ValueSource(strings = {"KEBAB", "snake_case", "1", "SNAKE;DROP"})
    void keyStyleNgoaiSnakeCamelBi400(String style) {
        FeedConfigDto d = valid();
        d.setKeyStyle(style);
        assertRejected(d, "keyStyle.invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"soPhieu", "so_phieu", "pl28ChiTiet", "pl28_chi_tiet", "a", "a1B2"})
    void tenTruongNhapDuocCaSnakeLanCamel(String name) {
        FeedConfigDto d = valid();
        d.getFields().set(0, field(null, "k", name, "MAIN"));
        assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"Hoa", "SoPhieu", "1abc", "_a", "so-phieu", "so phieu", "sốPhieu"})
    void tenTruongSaiKhuonBi400(String name) {
        tenTruongDocHaiHoacTrungTenCoDinhBiTuChoi(name);
    }

    @Test
    void tenTruongDai100DuocVaDai101Bi400() {
        FeedConfigDto ok = valid();
        ok.getFields().set(0, field(null, "k", "a".repeat(100), "MAIN"));
        assertThatCode(() -> validator.validate(ok, null)).doesNotThrowAnyException();
        FeedConfigDto bad = valid();
        bad.getFields().set(0, field(null, "k", "a".repeat(101), "MAIN"));
        assertRejected(bad, "targetName.invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CAMEL", "SNAKE"})
    void trungTenSauChuanHoaCungMucBi400(String style) {
        FeedConfigDto d = valid(); // đã có so_phieu
        d.setKeyStyle(style);
        d.getFields().add(field(null, "k", "soPhieu", "MAIN"));
        assertRejected(d, "field.duplicate");
    }

    @Test
    void trungTenSauChuanHoaGiuaMainVaDataCungMuc() {
        FeedConfigDto d = valid();
        d.getFields().add(field(null, "k", "soPhieu", "DATA"));
        assertRejected(d, "field.duplicate");
    }

    @Test
    void trungTenSauChuanHoaTrongCungLuoi() {
        FeedConfigDto d = valid(); // lưới chiTiet có mat_hang
        d.getFields().add(field("chiTiet", "k", "matHang", "MAIN"));
        assertRejected(d, "field.duplicate");
    }

    @Test
    void cungTenKhacMucKhongTrung() {
        FeedConfigDto d = valid(); // so_phieu ở gốc; cùng tên ở lưới là mức khác
        d.getFields().add(field("chiTiet", "k", "soPhieu", "MAIN"));
        assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
    }

    @Test
    void tenMangTrungTenMangKhacSauChuanHoa() {
        FeedConfigDto d = valid();
        d.getFields().add(field("chiTiet2", null, "chiTiet", "GRID")); // chi_tiet đã là tên mảng
        d.getFields().add(field("chiTiet", null, "chi_tiet", "GRID"));
        assertRejected(d, "grid.");
    }

    @Test
    void tenMangTrungTenTruongVungDauSauChuanHoa() {
        FeedConfigDto d = valid();
        d.getFields().set(1, field("chiTiet", null, "soPhieu", "GRID")); // trùng so_phieu của vùng đầu
        assertRejected(d, "nameCollision");
    }

    @ParameterizedTest
    @ValueSource(strings = {"phienBan", "daXoa", "duLieu", "soDong", "maNguon", "khoaNguon", "ngayCapNhatNguon",
            "trangThaiNguon", "phien_ban", "da_xoa"})
    void reservedNamesSoSauChuanHoaVeSnakeChanCaCamel(String name) {
        for (String style : List.of("SNAKE", "CAMEL")) {
            FeedConfigDto d = valid();
            d.setKeyStyle(style);
            d.getFields().add(field(null, "k", name, "DATA"));
            assertRejected(d, "targetName.invalid");

            FeedConfigDto grid = valid();
            grid.setKeyStyle(style);
            grid.getFields().set(1, field("chiTiet", null, name, "GRID"));
            assertRejected(grid, "targetName.invalid");

            FeedConfigDto cell = valid();
            cell.setKeyStyle(style);
            cell.getFields().add(field("chiTiet", "k", name, "MAIN"));
            assertRejected(cell, "targetName.invalid");
        }
    }

    @Test
    void targetTableVanGiuSnake() {
        FeedConfigDto d = valid();
        d.setTargetTable("pl28PhieuNhapKho");
        assertRejected(d, "targetTable.invalid");
    }

    // ---------------------------------------------------------------- §10 EN_CAMEL

    @ParameterizedTest
    @ValueSource(strings = {"table", "sourceCode", "sourceKey", "schemaVersion", "sourceUpdatedAt", "deleted",
            "sourceStatus", "data", "rowNo", "source_key", "row_no"})
    void enCamelChanBoKhoaCoDinhTiengAnhOMoiMuc(String name) {
        FeedConfigDto d = valid();
        d.setKeyStyle("EN_CAMEL");
        d.getFields().add(field(null, "k", name, "DATA"));
        assertRejected(d, "targetName.invalid");

        FeedConfigDto grid = valid();
        grid.setKeyStyle("EN_CAMEL");
        grid.getFields().set(1, field("chiTiet", null, name, "GRID"));
        assertRejected(grid, "targetName.invalid");

        FeedConfigDto cell = valid();
        cell.setKeyStyle("EN_CAMEL");
        cell.getFields().add(field("chiTiet", "k", name, "MAIN"));
        assertRejected(cell, "targetName.invalid");
    }

    @ParameterizedTest
    @ValueSource(strings = {"phienBan", "daXoa", "so_dong", "bang", "duLieu"})
    void enCamelKhongChanBoTiengVietCuaKieuKhac(String name) {
        FeedConfigDto d = valid();
        d.setKeyStyle("EN_CAMEL");
        d.getFields().add(field(null, "k", name, "MAIN"));
        assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"sourceKey", "data", "table", "rowNo"})
    void snakeVaCamelKhongChanTenTiengAnh(String name) {
        for (String style : List.of("SNAKE", "CAMEL")) {
            FeedConfigDto d = valid();
            d.setKeyStyle(style);
            d.getFields().add(field(null, "k", name, "MAIN"));
            assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
        }
    }

    @Test
    void enCamelTrungTenSauChuanHoaCamel() {
        FeedConfigDto d = valid();
        d.setKeyStyle("EN_CAMEL");
        d.getFields().add(field(null, "k", "soPhieu", "MAIN")); // so_phieu đã có ⇒ cùng khoá soPhieu
        assertRejected(d, "field.duplicate");
    }

    @Test
    void enCamelNhanTenTruongTuToCamelCuaSourceRef() {
        FeedConfigDto d = valid();
        d.setKeyStyle("EN_CAMEL");
        d.getFields().add(field(null, "k", "docNo", "MAIN"));
        d.getFields().add(field(null, "k", "approvalStatus", "DATA"));
        assertThatCode(() -> validator.validate(d, null)).doesNotThrowAnyException();
    }
}
