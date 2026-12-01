package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.entity.Goods;
import com.fis.inventory.entity.QualityMonthlyResult;
import com.fis.inventory.entity.QualityMonthlyResultValue;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.repository.GoodsRepository;
import com.fis.inventory.repository.QualityMonthlyResultValueRepository;
import com.fis.inventory.repository.QualityMonthlyStockRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Dựng dòng bảng: giá trị tự tính (Tổng / An toàn / Lượng xuất) và các ô theo cột lá của mẫu. */
class QualityMonthlyAssemblerTest {

    private static final QualityMonthlyTemplate GAO = QualityMonthlyTemplate.GAO.resolve(key -> null);
    private static final QualityMonthlyCatalog.Snapshot CATALOG = new QualityMonthlyCatalog.Snapshot(Map.of());

    private QualityMonthlyResultValueRepository valueRepository;
    private QualityMonthlyStockRepository stockRepository;
    private GoodsRepository goodsRepository;
    private QualityMonthlyLocations locations;
    private QualityMonthlyAssembler assembler;
    private QualityMonthlyAssembler.Context ctx;

    @BeforeEach
    void setUp() {
        valueRepository = mock(QualityMonthlyResultValueRepository.class);
        stockRepository = mock(QualityMonthlyStockRepository.class);
        goodsRepository = mock(GoodsRepository.class);
        locations = mock(QualityMonthlyLocations.class);
        assembler = new QualityMonthlyAssembler(valueRepository, stockRepository, goodsRepository, locations);
        ctx = new QualityMonthlyAssembler.Context(GAO, CATALOG, 1L, "Gạo tẻ", "Lương thực", Set.of(1L, 2L));
    }

    private static QualityMonthlyResult row(long id) {
        QualityMonthlyResult row = new QualityMonthlyResult();
        row.setId(id);
        row.setTemplateCode("GAO");
        row.setGoodsId(1L);
        row.setPeriodYear(2026);
        row.setPeriodMonth(10);
        row.setWarehouseId(4L);
        row.setSeqNo(1);
        row.setCheckDate(LocalDate.of(2026, 10, 7));
        row.setNote("ghi chú");
        row.setCreatedBy("hanx4");
        row.setCreatedAt(LocalDateTime.of(2026, 10, 30, 8, 15, 0));
        return row;
    }

    private static QualityMonthlyResultValue value(long resultId, String code, String value) {
        QualityMonthlyResultValue v = new QualityMonthlyResultValue();
        v.setResultId(resultId);
        v.setColCode(code);
        v.setValue(value);
        return v;
    }

    private static Map<Long, QualityMonthlyLocations.Info> infos() {
        return Map.of(4L, new QualityMonthlyLocations.Info(4L, "N1", "Ngăn 1", "K1", "Kho 1", "DK1 - Điểm kho 1",
                "Chi cục Hà Nội"));
    }

    private static boolean same(String expected, Object actual) {
        return actual instanceof BigDecimal b && new BigDecimal(expected).compareTo(b) == 0;
    }

    private void stockExports(Object[]... rows) {
        when(stockRepository.exports(eq(ctx.family()), anyCollection(), eq(LocalDate.of(2026, 10, 1)),
                eq(LocalDate.of(2026, 10, 31)))).thenReturn(List.of(rows));
    }

    // -------------------------------------------------------------------------------------------- hàng của mẫu

    private static Goods goods(long id) {
        return Goods.builder().goodsId(id).build();
    }

    @Test
    void goodsFamily_duyetTungTangDenHetCon() {
        when(goodsRepository.findByParentIdIn(List.of(1L))).thenReturn(List.of(goods(2), goods(3)));
        when(goodsRepository.findByParentIdIn(List.of(2L, 3L))).thenReturn(List.of(goods(4)));
        when(goodsRepository.findByParentIdIn(List.of(4L))).thenReturn(List.of());
        assertEquals(Set.of(1L, 2L, 3L, 4L), assembler.goodsFamily(1L));
    }

    @Test
    void goodsFamily_duLieuHongChaTroNguoc_khongLapVoHan() {
        when(goodsRepository.findByParentIdIn(any())).thenReturn(List.of(goods(1), goods(2)));
        assertEquals(Set.of(1L, 2L), assembler.goodsFamily(1L));
    }

    @Test
    void goodsFamily_khongCoTenHang_rong() {
        assertTrue(assembler.goodsFamily(null).isEmpty());
    }

    // -------------------------------------------------------------------------------------------- dựng dòng

    @Test
    void toDtos_tinhTongAnToanVaCacOHienThi() {
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(
                value(100, "QTY_N2", "140"), value(100, "QTY_AST", "60"), value(100, "N2_CONC", "99.8"),
                value(100, "NEG_PRESSURE", "-200 Pa"),
                value(100, "COLOR_TASTE_CODE", "0"), value(100, "MOLD_CODE", "0"), value(100, "LIVE_INSECT", "0"),
                value(100, "CONCLUSION_CODE", "0")));
        stockExports(
                new Object[]{4L, Timestamp.valueOf("2026-10-20 00:00:00"), new BigDecimal("25000"), "5"},
                new Object[]{4L, Timestamp.valueOf("2026-10-08 00:00:00"), new BigDecimal("18"), "11"});

        QualityMonthlyResultDto dto = assembler.toDtos(List.of(row(100)), ctx, infos()).get(0);

        assertEquals(100L, dto.getId());
        assertEquals("Gạo", dto.getTemplateName());
        assertEquals("Gạo tẻ", dto.getGoodsName());
        assertEquals("Lương thực", dto.getGoodsCategoryName());
        assertEquals("Chi cục Hà Nội", dto.getBranchName());
        assertEquals("N1", dto.getBinCode());
        assertEquals(LocalDate.of(2026, 10, 7), dto.getCheckDate());

        Map<String, Object> cells = dto.getCells();
        assertEquals("Chi cục Hà Nội", cells.get("chiCuc"));
        assertEquals("DK1 - Điểm kho 1", cells.get("diemKho"));
        assertEquals("Kho 1", cells.get("tenKho"));
        assertEquals("Ngăn 1", cells.get("tenNganLo"));
        assertEquals("N1", cells.get("maNganLo"));
        assertEquals("Gạo tẻ", cells.get("tenHang"));
        assertTrue(same("200", cells.get("tong")));
        assertTrue(same("200", cells.get("anToan")));
        assertFalse(cells.containsKey("khongAnToan"), "Không an toàn: ô còn lại để trống, không ghi 0");
        assertTrue(same("140", cells.get("QTY_N2")));
        assertTrue(same("99.8", cells.get("N2_CONC")));
        assertEquals("-200 Pa", cells.get("NEG_PRESSURE"));
        assertEquals("Đạt chỉ tiêu", cells.get("COLOR_TASTE_CODE_NAME"));
        assertEquals("Đạt chỉ tiêu", cells.get("CONCLUSION_CODE_NAME"));
        assertEquals("2026-10-07", cells.get("CHECK_DATE"));
        assertEquals("ghi chú", cells.get("NOTE"));
        assertEquals("08/10/2026, 20/10/2026", cells.get("ngayXuat"));
        assertTrue(same("43", cells.get("luongXuat")), "25000 kg = 25 tấn, cộng 18 tấn");
        assertEquals("hanx4", cells.get("nguoiImport"));
        assertEquals("30/10/2026 08:15:00", cells.get("ngayImport"));
    }

    @Test
    void toDtos_khongAnToan_dongVaoCotKhongAnToan() {
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(
                value(100, "QTY_N2", "140"), value(100, "COLOR_TASTE_CODE", "0"), value(100, "MOLD_CODE", "1")));
        Map<String, Object> cells = assembler.toDtos(List.of(row(100)), ctx, infos()).get(0).getCells();
        assertTrue(same("140", cells.get("tong")));
        assertFalse(cells.containsKey("anToan"), "An toàn: ô còn lại để trống, không ghi 0");
        assertTrue(same("140", cells.get("khongAnToan")));
        assertEquals("Không đạt chỉ tiêu", cells.get("MOLD_CODE_NAME"));
    }

    @Test
    void toDtos_khongCoPhieuXuat_oNgayXuatVaLuongXuatDeTrong() {
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(value(100, "QTY_N2", "10")));
        Map<String, Object> cells = assembler.toDtos(List.of(row(100)), ctx, infos()).get(0).getCells();
        assertFalse(cells.containsKey("ngayXuat"));
        assertFalse(cells.containsKey("luongXuat"));
    }

    @Test
    void toDtos_oTrongKhongCoKhoa_khongTinhViTriKhiKhongTraDuocKho() {
        QualityMonthlyResultDto dto = assembler.toDtos(List.of(row(100)), ctx, Map.of()).get(0);
        assertFalse(dto.getCells().containsKey("chiCuc"));
        assertTrue(dto.getCells().containsKey("CHECK_DATE"), "ngày kiểm tra là dữ liệu của chính dòng");
        assertNull(dto.getBinCode());
        assertTrue(same("0", dto.getCells().get("tong")));
    }

    @Test
    void toDtos_valuesChiGomCotNhapCuaMau() {
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(
                value(100, "QTY_N2", "10"), value(100, "COT_LA", "x")));
        Map<String, String> values = assembler.toDtos(List.of(row(100)), ctx, infos()).get(0).getValues();
        assertEquals(Map.of("QTY_N2", "10"), values);
    }

    @Test
    void toDtos_nhieuDong_moiDongDungGiaTriCuaMinh() {
        when(valueRepository.findByResultIdIn(anyCollection())).thenReturn(List.of(
                value(100, "QTY_N2", "1"), value(101, "QTY_N2", "2")));
        QualityMonthlyResult second = row(101);
        second.setWarehouseId(5L);
        List<QualityMonthlyResultDto> dtos = assembler.toDtos(List.of(row(100), second), ctx, infos());
        assertTrue(same("1", dtos.get(0).getCells().get("tong")));
        assertTrue(same("2", dtos.get(1).getCells().get("tong")));
        // Ngăn/lô 5 không có trong bảng vị trí: dòng vẫn dựng, chỉ thiếu cột vị trí.
        assertFalse(dtos.get(1).getCells().containsKey("tenNganLo"));
    }

    @Test
    void toDtos_rongThiRong() {
        assertTrue(assembler.toDtos(List.of(), ctx, Map.of()).isEmpty());
    }

    // -------------------------------------------------------------------------------------------- lượng xuất

    @Test
    void exports_nhomTheoNganLoVaDoiRaTan() {
        stockExports(
                new Object[]{4L, Timestamp.valueOf("2026-10-20 10:00:00"), new BigDecimal("500"), "5"},
                new Object[]{4L, Timestamp.valueOf("2026-10-20 15:00:00"), new BigDecimal("500"), "5"},
                new Object[]{5L, Timestamp.valueOf("2026-10-02 00:00:00"), new BigDecimal("7.5"), null});
        Map<Long, QualityMonthlyAssembler.ExportInfo> exports = assembler.exports(ctx, List.of(4L, 5L), 2026, 10);
        assertEquals(2, exports.get(4L).dates().size(), "mỗi phiếu một dòng, bỏ trùng ngày khi ghép chuỗi");
        assertEquals("20/10/2026", QualityMonthlyCalculator.joinDates(exports.get(4L).dates()));
        assertEquals(0, new BigDecimal("1").compareTo(exports.get(4L).tons()));
        assertEquals(0, new BigDecimal("7.5").compareTo(exports.get(5L).tons()), "ĐVT trống: giữ nguyên");
    }

    @Test
    void exports_khongCoNganLoHoacHang_rong() {
        assertTrue(assembler.exports(ctx, List.of(), 2026, 10).isEmpty());
        QualityMonthlyAssembler.Context empty = new QualityMonthlyAssembler.Context(GAO, CATALOG, 1L, "Gạo tẻ", null, Set.of());
        assertTrue(assembler.exports(empty, List.of(4L), 2026, 10).isEmpty());
    }

    @Test
    void exports_khoangNgayLaCaThangCuaKy() {
        when(stockRepository.exports(eq(ctx.family()), anyCollection(), eq(LocalDate.of(2026, 2, 1)),
                eq(LocalDate.of(2026, 2, 28)))).thenReturn(List.<Object[]>of(
                new Object[]{4L, Timestamp.valueOf("2026-02-28 00:00:00"), BigDecimal.ONE, "11"}));
        assertEquals(1, assembler.exports(ctx, List.of(4L), 2026, 2).size());
    }

    @Test
    void toTons_theoMaUnit() {
        // 5 = kg, 11 = Tấn (AP_DOMAIN TYPE='UNIT'); không đọc theo chữ.
        assertEquals(0, new BigDecimal("2").compareTo(QualityMonthlyAssembler.toTons(new BigDecimal("2000"), "5")));
        assertEquals(0, new BigDecimal("2").compareTo(QualityMonthlyAssembler.toTons(new BigDecimal("2"), "11")));
        assertEquals(0, new BigDecimal("2").compareTo(QualityMonthlyAssembler.toTons(new BigDecimal("2"), null)));
        // Mã cũ dạng chữ không còn được nhận: giữ nguyên số lượng.
        assertEquals(0, new BigDecimal("2000").compareTo(QualityMonthlyAssembler.toTons(new BigDecimal("2000"), "KG")));
    }

    @Test
    void toLocalDate_nhanMoiKieuThoiGianCuaDriver() {
        LocalDate expected = LocalDate.of(2026, 10, 8);
        assertEquals(expected, QualityMonthlyAssembler.toLocalDate(Timestamp.valueOf("2026-10-08 23:59:59")));
        assertEquals(expected, QualityMonthlyAssembler.toLocalDate(LocalDateTime.of(2026, 10, 8, 1, 0)));
        assertEquals(expected, QualityMonthlyAssembler.toLocalDate(expected));
        assertEquals(expected, QualityMonthlyAssembler.toLocalDate(java.sql.Date.valueOf(expected)));
        assertEquals(expected, QualityMonthlyAssembler.toLocalDate(new java.util.Date(Timestamp.valueOf("2026-10-08 12:00:00").getTime())));
        assertNull(QualityMonthlyAssembler.toLocalDate("2026-10-08"));
        assertNull(QualityMonthlyAssembler.toLocalDate(null));
    }
}
