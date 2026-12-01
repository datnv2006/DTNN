package com.fis.feed.model;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class FeedKeyStyleTest {

    @ParameterizedTest
    @CsvSource({
            "so_phieu,soPhieu",
            "pl28_chi_tiet_phieu_nhap_kho,pl28ChiTietPhieuNhapKho",
            "pl29_phan_bo_quyet_dinh_xuat,pl29PhanBoQuyetDinhXuat",
            "ngay_cap_nhat_nguon,ngayCapNhatNguon",
            "x,x",
            "a1_b2,a1B2",
            "so_dong,soDong"})
    void khuHoiSnakeCamelChinhXac(String snake, String camel) {
        assertThat(FeedKeyStyle.toCamel(snake)).isEqualTo(camel);
        assertThat(FeedKeyStyle.toSnake(camel)).isEqualTo(snake);
        assertThat(FeedKeyStyle.toSnake(FeedKeyStyle.toCamel(snake))).isEqualTo(snake);
        assertThat(FeedKeyStyle.toCamel(FeedKeyStyle.toSnake(camel))).isEqualTo(camel);
    }

    @ParameterizedTest
    @ValueSource(strings = {"so_phieu", "pl28_chi_tiet", "x", "a1b2"})
    void toSnakeKhongDoiTenDaLaSnake(String snake) {
        assertThat(FeedKeyStyle.toSnake(snake)).isEqualTo(snake);
    }

    @ParameterizedTest
    @ValueSource(strings = {"soPhieu", "pl28ChiTiet", "x", "a1b2"})
    void toCamelKhongDoiTenDaLaCamel(String camel) {
        assertThat(FeedKeyStyle.toCamel(camel)).isEqualTo(camel);
    }

    @Test
    void chuSoGiuNguyen() {
        assertThat(FeedKeyStyle.toCamel("pl28_chi")).isEqualTo("pl28Chi");
        assertThat(FeedKeyStyle.toSnake("pl28Chi")).isEqualTo("pl28_chi");
    }

    @Test
    void chuSoDungDauDoanOnDinhTuVongHai() {
        String camel = FeedKeyStyle.toCamel("chi_tiet_2");
        assertThat(camel).isEqualTo("chiTiet2");
        String snake = FeedKeyStyle.toSnake(camel);
        assertThat(snake).isEqualTo("chi_tiet2");
        assertThat(FeedKeyStyle.toCamel(snake)).isEqualTo(camel);
        assertThat(FeedKeyStyle.toSnake(FeedKeyStyle.toCamel(snake))).isEqualTo(snake);
    }

    @Test
    void bienKhongNemVaKhongSinhGachDoi() {
        assertThat(FeedKeyStyle.toSnake(null)).isNull();
        assertThat(FeedKeyStyle.toCamel("")).isEmpty();
        assertThat(FeedKeyStyle.toSnake("a_B")).isEqualTo("a_b");
        assertThat(FeedKeyStyle.toCamel("a__b")).isEqualTo("aB");
    }

    @Test
    void applyVaParse() {
        assertThat(FeedKeyStyle.apply("soPhieu", "SNAKE")).isEqualTo("so_phieu");
        assertThat(FeedKeyStyle.apply("so_phieu", "CAMEL")).isEqualTo("soPhieu");
        assertThat(FeedKeyStyle.apply("soPhieu", null)).isEqualTo("so_phieu");
        assertThat(FeedKeyStyle.parse(null)).isEqualTo("EN_CAMEL");
        assertThat(FeedKeyStyle.parse(" ")).isEqualTo("EN_CAMEL");
        assertThat(FeedKeyStyle.parse("camel")).isEqualTo("CAMEL");
        assertThat(FeedKeyStyle.parse("KEBAB")).isNull();
    }

    @Test
    void tenCoDinhCuaBanTinChuyenDungSangCamel() {
        assertThat(FeedKind.RESERVED_NAMES).isNotEmpty()
                .allSatisfy(n -> assertThat(FeedKeyStyle.toSnake(FeedKeyStyle.toCamel(n))).isEqualTo(n));
        assertThat(FeedKeyStyle.toCamel("ngay_cap_nhat_nguon")).isEqualTo("ngayCapNhatNguon");
        assertThat(FeedKeyStyle.toCamel("khoa_nguon")).isEqualTo("khoaNguon");
    }

    @Test
    void definitionKieuLaThanhSnake() {
        FeedDefinition d = new FeedDefinition(1L, "DOC", "PNK", null, java.util.List.of(), "t", "X", "1.0", "dwh", "t",
                true, java.util.List.of(), "KEBAB");
        assertThat(d.keyStyle()).isEqualTo("SNAKE");
    }

    @Test
    void enCamelKhoaCoDinhTiengAnhVaTenTruongCamel() {
        assertThat(FeedKeyStyle.fixedKey("bang", "EN_CAMEL")).isEqualTo("table");
        assertThat(FeedKeyStyle.fixedKey("ma_nguon", "EN_CAMEL")).isEqualTo("sourceCode");
        assertThat(FeedKeyStyle.fixedKey("khoa_nguon", "EN_CAMEL")).isEqualTo("sourceKey");
        assertThat(FeedKeyStyle.fixedKey("phien_ban", "EN_CAMEL")).isEqualTo("schemaVersion");
        assertThat(FeedKeyStyle.fixedKey("ngay_cap_nhat_nguon", "EN_CAMEL")).isEqualTo("sourceUpdatedAt");
        assertThat(FeedKeyStyle.fixedKey("da_xoa", "EN_CAMEL")).isEqualTo("deleted");
        assertThat(FeedKeyStyle.fixedKey("trang_thai_nguon", "EN_CAMEL")).isEqualTo("sourceStatus");
        assertThat(FeedKeyStyle.fixedKey("du_lieu", "EN_CAMEL")).isEqualTo("data");
        assertThat(FeedKeyStyle.fixedKey("so_dong", "EN_CAMEL")).isEqualTo("rowNo");
        assertThat(FeedKeyStyle.apply("pl28_chi_tiet_phieu_nhap_kho", "EN_CAMEL")).isEqualTo("pl28ChiTietPhieuNhapKho");
        assertThat(FeedKeyStyle.toCamel("approval_status")).isEqualTo("approvalStatus");
    }

    @Test
    void snakeVaCamelKhoaCoDinhKhongDoi() {
        assertThat(FeedKeyStyle.fixedKey("khoa_nguon", "SNAKE")).isEqualTo("khoa_nguon");
        assertThat(FeedKeyStyle.fixedKey("khoa_nguon", "CAMEL")).isEqualTo("khoaNguon");
        assertThat(FeedKeyStyle.fixedKey("khoa_nguon", null)).isEqualTo("khoa_nguon");
    }

    @Test
    void reservedTheoKieuSoSauChuanHoa() {
        assertThat(FeedKeyStyle.reservedNames("EN_CAMEL")).containsExactlyInAnyOrder("table", "sourceCode", "sourceKey",
                "schemaVersion", "sourceUpdatedAt", "deleted", "sourceStatus", "data", "rowNo");
        assertThat(FeedKeyStyle.reservedNames("SNAKE")).containsExactlyInAnyOrderElementsOf(FeedKind.RESERVED_NAMES);
        assertThat(FeedKeyStyle.reservedNames("CAMEL")).contains("phienBan", "daXoa", "soDong").hasSize(9);
        assertThat(FeedKeyStyle.isReserved("source_key", "EN_CAMEL")).isTrue();
        assertThat(FeedKeyStyle.isReserved("phienBan", "EN_CAMEL")).isFalse();
        assertThat(FeedKeyStyle.isReserved("phienBan", "SNAKE")).isTrue();
        assertThat(FeedKeyStyle.isReserved("sourceKey", "CAMEL")).isFalse();
    }

    @Test
    void macDinhEnCamelKhiBoTrongNhungDefinitionDungTayVeSnake() {
        assertThat(FeedKeyStyle.parse(null)).isEqualTo("EN_CAMEL");
        assertThat(FeedKeyStyle.DEFAULT).isEqualTo("EN_CAMEL");
        FeedDefinition d = new FeedDefinition(1L, "DOC", "PNK", null, java.util.List.of(), "t", "X", "1.0", "dwh", "t",
                true, java.util.List.of(), null);
        assertThat(d.keyStyle()).isEqualTo("SNAKE");
    }
}
