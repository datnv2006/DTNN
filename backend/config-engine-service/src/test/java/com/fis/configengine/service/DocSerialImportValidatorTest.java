package com.fis.configengine.service;

import com.fis.configengine.service.DocGridSerialService.Wh;
import com.fis.configengine.service.DocSerialImportValidator.Context;
import com.fis.configengine.service.DocSerialImportValidator.Line;
import com.fis.configengine.service.DocSerialImportValidator.StockSerial;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Luật kiểm tra file serial (xuat-hang-theo-serial.md §3), cây kho và file mẫu.
 */
class DocSerialImportValidatorTest {

    private static final Long GOODS = 10L;
    private static final Context CTX = new Context(GOODS, 3, "01/2026/PXK-X");

    private static Line line(String serial) {
        return new Line(serial, null, null, null);
    }

    private static StockSerial stock(String serial) {
        return new StockSerial(serial, GOODS, "MPD-H30", true, "A1", "01");
    }

    private static List<String> reasons(DocSerialImportValidator.Result result) {
        return result.issues().stream().map(i -> i.serialNo() + ":" + i.reasonKey()).toList();
    }

    @Test
    void fileHopLe_khongCoLoi() {
        var result = DocSerialImportValidator.validate(List.of(line("S1"), line("S2")),
                Map.of("S1", stock("S1"), "S2", stock("S2")), Map.of(), CTX);

        assertThat(result.ok()).isTrue();
    }

    @Test
    void quaSoLuongPhieu_baoLoiVuotVaVanKiemTungDong() {
        var lines = List.of(line("S1"), line("S2"), line("S3"), line("S4"));
        var all = Map.of("S1", stock("S1"), "S2", stock("S2"), "S3", stock("S3"), "S4", stock("S4"));

        var result = DocSerialImportValidator.validate(lines, all, Map.of(), CTX);

        assertThat(result.exceedCount()).isEqualTo(4);
        assertThat(result.ok()).isFalse();
    }

    @Test
    void khongCoTrongKho_khacMatHang_khacViTri() {
        Map<String, StockSerial> stock = Map.of(
                "OTHER_GOODS", new StockSerial("OTHER_GOODS", 99L, "X", true, "A1", "01"),
                "OTHER_LOC", new StockSerial("OTHER_LOC", GOODS, "MPD-H30", false, "B2", "02"));

        var result = DocSerialImportValidator.validate(
                List.of(line("MISSING"), line("OTHER_GOODS"), line("OTHER_LOC")), stock, Map.of(), CTX);

        assertThat(reasons(result)).containsExactly(
                "MISSING:docSerial.reason.notInStock",
                "OTHER_GOODS:docSerial.reason.otherGoods",
                "OTHER_LOC:docSerial.reason.otherLocation");
    }

    @Test
    void maHangNganLoTrongFileKhongKhop_chiKiemKhiCoGiaTri() {
        var result = DocSerialImportValidator.validate(List.of(
                        new Line("A", "SAI-HANG", null, null),
                        new Line("B", "mpd-h30", "SAI-NGAN", null),      // mã hàng khớp (không phân biệt hoa thường), ngăn sai
                        new Line("C", " ", "a1", "SAI-LO"),               // ô trống = không đối chiếu
                        new Line("D", "MPD-H30", "A1", "01")),            // khớp hết
                Map.of("A", stock("A"), "B", stock("B"), "C", stock("C"), "D", stock("D")), Map.of(), new Context(GOODS, null, null));

        assertThat(reasons(result)).containsExactly(
                "A:docSerial.reason.goodsCode",
                "B:docSerial.reason.compartmentCode",
                "C:docSerial.reason.lotCode");
    }

    @Test
    void daDungOPhieuKhac_kemSoPhieu_vaTrungTrongFile() {
        var result = DocSerialImportValidator.validate(List.of(line("S1"), line("S1"), line("S2")),
                Map.of("S1", stock("S1"), "S2", stock("S2")), Map.of("S2", "02/2026/PXK-Y"), CTX);

        assertThat(reasons(result)).containsExactly("S1:docSerial.reason.duplicate", "S2:docSerial.reason.usedElsewhere");
        assertThat(result.issues().get(1).arg()).isEqualTo("02/2026/PXK-Y");
    }

    @Test
    void cayKho_laySerialTheoNhanhVaNhanRaNganLo() {
        Map<Long, Wh> tree = Map.of(
                1L, new Wh(1L, "DK1", "SITE", null),
                2L, new Wh(2L, "NKA", "BUILDING", 1L),
                3L, new Wh(3L, "A1", "COMPARTMENT", 2L),
                4L, new Wh(4L, "L01", "LOT", 3L),
                5L, new Wh(5L, "NKB", "BUILDING", 1L));

        assertThat(DocGridSerialService.descendantsOrSelf(tree, 2L)).containsExactlyInAnyOrder(2L, 3L, 4L);
        assertThat(DocGridSerialService.descendantsOrSelf(tree, 99L)).isEmpty();
        assertThat(DocGridSerialService.codeAtLevel(tree, 4L, "COMPARTMENT")).isEqualTo("A1");
        assertThat(DocGridSerialService.codeAtLevel(tree, 4L, "LOT")).isEqualTo("L01");
        assertThat(DocGridSerialService.codeAtLevel(tree, 3L, "LOT")).isNull();   // serial để ở ngăn, chưa vào lô
    }

    @Test
    void fileMau_mauNhapSerial_mot_dong_tieu_de_dung_4_cot() throws Exception {
        byte[] bytes = new DocGridSerialService(null).template();

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet sheet = wb.getSheetAt(0);
            assertThat(sheet.getLastRowNum()).isZero();
            assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 4);
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Số serial");
            assertThat(sheet.getRow(0).getCell(3).getStringCellValue()).isEqualTo("Mã lô kho");
        }
    }
}
