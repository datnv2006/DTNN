package com.fis.inventory.service.impl;

import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawCell;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawRow;
import com.fis.inventory.service.impl.QualityMonthlyImporter.Checked;
import com.fis.inventory.service.impl.QualityMonthlyImporter.RowOutcome;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Luật kiểm từng dòng file nhập — kiểm NGUYÊN VĂN thông báo md quy định (đọc từ messages_vi.properties thật).
 *
 * <p>Cây kho dựng tay: Chi cục 1 › Điểm kho 2 › Kho K1 (3) › Ngăn N1 (4, không chia lô), Ngăn N2 (5) có Lô L1 (6);
 * Kho K2 (7) › Ngăn N9 (8).</p>
 */
class QualityMonthlyImporterTest {

    private static final QualityMonthlyTemplate GAO = QualityMonthlyTemplate.GAO.resolve(key -> null);
    private static final Long N1 = 4L;
    private static final Long L1 = 6L;

    private QualityMonthlyImporter importer;
    private QualityMonthlyLocations.ImportLookup lookup;

    private static Warehouse node(Long id, String code, Long parentId, String level) {
        return Warehouse.builder().id(id).code(code).name("Tên " + code).parentId(parentId).whLevel(level).status(1).build();
    }

    @BeforeEach
    void setUp() {
        importer = new QualityMonthlyImporter(TestMessages.vi());
        Map<Long, Warehouse> chain = new HashMap<>();
        for (Warehouse w : List.of(
                node(1L, "CC1", null, WarehouseTreeHelper.BRANCH), node(2L, "DK1", 1L, WarehouseTreeHelper.SITE),
                node(3L, "K1", 2L, WarehouseTreeHelper.BUILDING), node(N1, "N1", 3L, WarehouseTreeHelper.COMPARTMENT),
                node(5L, "N2", 3L, WarehouseTreeHelper.COMPARTMENT), node(L1, "L1", 5L, WarehouseTreeHelper.LOT),
                node(7L, "K2", 2L, WarehouseTreeHelper.BUILDING), node(8L, "N9", 7L, WarehouseTreeHelper.COMPARTMENT))) {
            chain.put(w.getId(), w);
        }
        Map<String, List<Warehouse>> byCode = new HashMap<>();
        chain.values().forEach(w -> byCode.computeIfAbsent(w.getCode().toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(w));
        lookup = new QualityMonthlyLocations.ImportLookup(byCode, chain, Set.of(5L));
    }

    private static RawCell text(String value) {
        return value == null || value.isEmpty() ? RawCell.EMPTY : new RawCell(value, null);
    }

    /** Dòng hợp lệ của mẫu Gạo (14 cột); {@code overrides} ghi đè theo CHỈ SỐ CỘT. */
    private static RawRow row(int line, Map<Integer, String> overrides) {
        String[] base = {"K1", "N1", "140", "", "99.8", "", "13,9", "1.12", "0", "0", "0", "0", "", ""};
        List<RawCell> cells = new ArrayList<>();
        for (int c = 0; c < base.length; c++) {
            cells.add(text(overrides.containsKey(c) ? overrides.get(c) : base[c]));
        }
        return new RawRow(line - 1, line, cells);
    }

    private QualityMonthlyImporter.Context context(Set<Long> existing, Set<Long> stock) {
        return new QualityMonthlyImporter.Context(GAO, lookup, existing, stock, "Gạo tẻ", 10, 2026);
    }

    private List<RowOutcome> validate(List<RawRow> rows) {
        return importer.validate(rows, context(Set.of(), Set.of(N1, L1)));
    }

    // -------------------------------------------------------------------------------------------- dòng hợp lệ

    @Test
    void dongHopLe_chuanHoaGiaTriVaTraNganLo() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(12, "07/10/2026", 13, "Ghi chú tự do")))).get(0);
        assertTrue(outcome.valid(), outcome.errors().toString());
        QualityMonthlyImporter.Parsed parsed = outcome.parsed();
        assertEquals(N1, parsed.leaf().getId());
        assertEquals(LocalDate.of(2026, 10, 7), parsed.checkDate());
        assertEquals("Ghi chú tự do", parsed.note());
        assertEquals("140", parsed.values().get("QTY_N2"));
        assertEquals("99.8", parsed.values().get("N2_CONC"));
        assertEquals("13.9", parsed.values().get("MOISTURE"), "13,9 → 13.9");
        assertEquals("1.12", parsed.values().get("YELLOW_GRAIN"));
        assertEquals("0", parsed.values().get("COLOR_TASTE_CODE"));
        assertEquals("0", parsed.values().get("CONCLUSION_CODE"));
        // Ô trống không có chỗ trong values; ngày / ghi chú nằm ở trường riêng chứ không trong values.
        assertFalse(parsed.values().containsKey("QTY_AST"));
        assertFalse(parsed.values().containsKey("CHECK_DATE"));
        assertFalse(parsed.values().containsKey("NOTE"));
        assertFalse(parsed.values().containsKey("MA_KHO"));
    }

    @Test
    void lo_nhapMaLoHopLe() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(0, "K1", 1, "L1")))).get(0);
        // Lô L1 nằm trong Ngăn N2 thuộc K1.
        assertTrue(outcome.valid(), outcome.errors().toString());
        assertEquals(L1, outcome.parsed().leaf().getId());
    }

    @Test
    void maKhoVaMaNganLo_khongPhanBietHoaThuong() {
        assertTrue(validate(List.of(row(4, Map.of(0, "k1", 1, "n1")))).get(0).valid());
    }

    @Test
    void soDangExcelVaGachNgang() {
        // "-" = không có giá trị: không lỗi, không lưu.
        RowOutcome outcome = validate(List.of(row(4, Map.of(2, "1,040", 3, "-")))).get(0);
        assertTrue(outcome.valid(), outcome.errors().toString());
        assertEquals("1040", outcome.parsed().values().get("QTY_N2"));
        assertFalse(outcome.parsed().values().containsKey("QTY_AST"));
    }

    @Test
    void ketLuanKhongBatBuoc_nhapThiPhaiLa0Hoac1() {
        assertTrue(validate(List.of(row(4, Map.of(11, "")))).get(0).valid());
        assertEquals("1", validate(List.of(row(4, Map.of(11, "1")))).get(0).parsed().values().get("CONCLUSION_CODE"));
    }

    // -------------------------------------------------------------------------------------------- lỗi từng ô (nguyên văn md)

    @Test
    void oBatBuocTrong_thieuTenCot() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(8, "", 9, "")))).get(0);
        assertEquals(List.of("Thiếu Mã Màu sắc, mùi vị", "Thiếu Mã Tình trạng nấm mốc"), outcome.errors());
        assertNull(outcome.parsed());
    }

    @Test
    void maKhoHoacMaNganLoTrong_thieuVaKhongDoiChieuViTri() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(0, "")))).get(0);
        assertEquals(List.of("Thiếu Mã Kho"), outcome.errors(), "chỉ đối chiếu vị trí khi có đủ cả 2 mã");
    }

    @Test
    void oSoKhongDocDuoc() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(2, "abc", 6, "13,9x")))).get(0);
        assertEquals(List.of("BQ N2 không phải số", "Độ ẩm (%) không phải số"), outcome.errors());
    }

    @Test
    void maKhongPhaiZeroHoacMot() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(8, "2", 11, "Đạt")))).get(0);
        assertEquals(List.of(
                "Mã Màu sắc, mùi vị \"2\" không có trong DM kết luận (CONC_OF_IND: 0, 1)",
                "Kết luận \"Đạt\" không có trong DM kết luận (CONC_OF_IND: 0, 1)"), outcome.errors());
    }

    @Test
    void ngaySai() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(12, "31/02/2026")))).get(0);
        assertEquals(List.of("Thời điểm kiểm tra sai định dạng ngày (dd/mm/yyyy)"), outcome.errors());
    }

    @Test
    void ngayExcel_oNgayDaDocSan() {
        List<RawCell> cells = new ArrayList<>(row(4, Map.of()).cells());
        cells.set(12, new RawCell("07/10/2026", LocalDate.of(2026, 10, 7)));
        RowOutcome outcome = validate(List.of(new RawRow(3, 4, cells))).get(0);
        assertEquals(LocalDate.of(2026, 10, 7), outcome.parsed().checkDate());
    }

    @Test
    void chuQuaDai_theoGioiHanCuaCot() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(5, "x".repeat(101), 13, "y".repeat(1001))))).get(0);
        assertEquals(List.of("Áp suất âm không được dài quá 100 ký tự", "Ghi chú không được dài quá 1000 ký tự"),
                outcome.errors());
        assertTrue(validate(List.of(row(4, Map.of(5, "x".repeat(100), 13, "y".repeat(1000))))).get(0).valid());
    }

    @Test
    void motDongNhieuLoi_ghiTatCaTheoThuTuCot() {
        RowOutcome outcome = validate(List.of(row(4, Map.of(2, "abc", 8, "", 12, "xx")))).get(0);
        assertEquals(List.of("BQ N2 không phải số", "Thiếu Mã Màu sắc, mùi vị",
                "Thời điểm kiểm tra sai định dạng ngày (dd/mm/yyyy)"), outcome.errors());
    }

    // -------------------------------------------------------------------------------------------- vị trí kho

    @Test
    void maKhoKhongCoTrongDanhMuc() {
        assertEquals(List.of("Mã Kho \"ZZ\" không có trong Danh mục kho (sheet DM kho)"),
                validate(List.of(row(4, Map.of(0, "ZZ")))).get(0).errors());
        // N1 là Ngăn, không phải nhà kho.
        assertEquals(List.of("Mã Kho \"N1\" không có trong Danh mục kho (sheet DM kho)"),
                validate(List.of(row(4, Map.of(0, "N1")))).get(0).errors());
    }

    @Test
    void maNganLoKhongCoTrongDanhMuc() {
        assertEquals(List.of("Mã ngăn/lô \"Q9\" không có trong Danh mục kho (sheet DM kho)"),
                validate(List.of(row(4, Map.of(1, "Q9")))).get(0).errors());
        // K2 là nhà kho, không phải ngăn/lô.
        assertEquals(List.of("Mã ngăn/lô \"K2\" không có trong Danh mục kho (sheet DM kho)"),
                validate(List.of(row(4, Map.of(1, "K2")))).get(0).errors());
    }

    @Test
    void nganLoKhongThuocNhaKhoDaNhap() {
        assertEquals(List.of("Mã ngăn/lô \"N9\" không thuộc Mã Kho \"K1\""),
                validate(List.of(row(4, Map.of(1, "N9")))).get(0).errors());
    }

    @Test
    void nganDaChiaLo_phaiNhapMaLo() {
        assertEquals(List.of("Ngăn \"N2\" có chia lô — nhập mã lô (sheet DM kho)"),
                validate(List.of(row(4, Map.of(1, "N2")))).get(0).errors());
    }

    @Test
    void nganLoKhongChuaHangCuaMau_theoTonKho() {
        List<RowOutcome> outcomes = importer.validate(List.of(row(4, Map.of())), context(Set.of(), Set.of(L1)));
        assertEquals(List.of("Ngăn/lô \"N1\" không chứa hàng Gạo tẻ (theo tồn kho)"), outcomes.get(0).errors());
    }

    @Test
    void kiemHangChiKhiMaNganLoHopLe() {
        // Mã sai: chỉ báo mã sai, không thêm câu "không chứa hàng".
        List<RowOutcome> outcomes = importer.validate(List.of(row(4, Map.of(1, "Q9"))), context(Set.of(), Set.of()));
        assertEquals(1, outcomes.get(0).errors().size());
    }

    // -------------------------------------------------------------------------------------------- trùng

    @Test
    void daCoTrongKyTrenMan_batKeMau() {
        List<RowOutcome> outcomes = importer.validate(List.of(row(4, Map.of())), context(Set.of(N1), Set.of(N1)));
        assertEquals(List.of("Ngăn/lô \"N1\" kỳ 10/2026 đã có trên màn"), outcomes.get(0).errors());
    }

    @Test
    void trungDongTruocTrongFile_baoSoDongExcelCuaDongDau() {
        List<RowOutcome> outcomes = validate(List.of(row(4, Map.of()), row(5, Map.of(0, "K1", 1, "L1")), row(6, Map.of())));
        assertTrue(outcomes.get(0).valid());
        assertTrue(outcomes.get(1).valid());
        assertEquals(List.of("Ngăn/lô \"N1\" kỳ 10/2026 trùng dòng 4 trong file"), outcomes.get(2).errors());
    }

    @Test
    void kiemTrungChiKhiDongKhongConLoiKhac() {
        // Dòng 5 lỗi số nên KHÔNG tính là "dòng đầu" của N1: dòng 6 không bị báo trùng với dòng 5.
        List<RowOutcome> outcomes = validate(List.of(row(5, Map.of(2, "abc")), row(6, Map.of())));
        assertEquals(List.of("BQ N2 không phải số"), outcomes.get(0).errors());
        assertTrue(outcomes.get(1).valid(), outcomes.get(1).errors().toString());
        // Và dòng đã lỗi trùng-hệ-thống thì chỉ báo lỗi khác, không thêm "đã có trên màn".
        RowOutcome both = importer.validate(List.of(row(4, Map.of(2, "abc"))), context(Set.of(N1), Set.of(N1))).get(0);
        assertEquals(List.of("BQ N2 không phải số"), both.errors());
    }

    @Test
    void thangMotChuSo_kyHienThiHaiChuSo() {
        QualityMonthlyImporter.Context march = new QualityMonthlyImporter.Context(GAO, lookup, Set.of(N1), Set.of(N1),
                "Gạo tẻ", 3, 2026);
        assertEquals(List.of("Ngăn/lô \"N1\" kỳ 03/2026 đã có trên màn"),
                importer.validate(List.of(row(4, Map.of())), march).get(0).errors());
    }

    // -------------------------------------------------------------------------------------------- popup Sửa

    @Test
    void checkColumns_boQuaHaiCotViTriKhiSua() {
        Checked checked = importer.checkColumns(GAO, c -> text(c == 8 || c == 9 ? "0" : ""), false);
        assertTrue(checked.errors().isEmpty(), checked.errors().toString());
        assertNull(checked.buildingCode());
        assertNull(checked.binCode());
    }

    @Test
    void checkColumns_maCamQuanVanBatBuocKhiSua() {
        Checked checked = importer.checkColumns(GAO, c -> RawCell.EMPTY, false);
        assertEquals(List.of("Thiếu Mã Màu sắc, mùi vị", "Thiếu Mã Tình trạng nấm mốc"), checked.errors());
    }

    @Test
    void checkColumns_cellNullDuocCoiLaTrong() {
        Checked checked = importer.checkColumns(GAO, c -> null, false);
        assertEquals(2, checked.errors().size());
        assertNotNull(checked.values());
    }
}
