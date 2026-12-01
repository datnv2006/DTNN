package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityMonthlyMetaDto;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.CriteriaRow;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.ImportException;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.RawRow;
import com.fis.inventory.service.impl.QualityMonthlyExcelHelper.ReadResult;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** File Excel của màn Import báo cáo chất lượng theo tháng: file mẫu, đọc + kiểm tiêu đề, file kết quả, xuất danh sách. */
class QualityMonthlyExcelHelperTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 10, 30);

    private final QualityMonthlyExcelHelper helper = new QualityMonthlyExcelHelper();

    private static QualityMonthlyTemplate resolved(QualityMonthlyTemplate template) {
        return template.resolve(key -> null);
    }

    private static QualityMonthlyLocations.LeafRow leaf() {
        return new QualityMonthlyLocations.LeafRow(4L, "CC1", "Chi cục Hà Nội", "DK1", "Điểm kho 1", "K1", "Kho 1", "N1",
                "Ngăn 1", false);
    }

    private byte[] template(QualityMonthlyTemplate template) {
        return helper.buildTemplate(resolved(template), List.of(leaf()), Map.of(4L, "Gạo tẻ hạt dài"),
                List.of(new CriteriaRow("GAO-01", "Gạo tẻ", "Chỉ tiêu cảm quan", "GAO-01-01", "Màu sắc", "Màu tự nhiên", "")),
                List.of(QualityMonthlyMetaDto.CodeOption.builder().code("0").name("Đạt chỉ tiêu").build(),
                        QualityMonthlyMetaDto.CodeOption.builder().code("1").name("Không đạt chỉ tiêu").build()),
                "Lô", "Ngăn", TODAY);
    }

    private static Workbook open(byte[] bytes) throws IOException {
        return WorkbookFactory.create(new ByteArrayInputStream(bytes));
    }

    private static byte[] write(Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        workbook.close();
        return out.toByteArray();
    }

    // -------------------------------------------------------------------------------------------- file mẫu

    @Test
    void fileMau_bonSheetDungThuTuVaTen() throws IOException {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            try (Workbook workbook = open(template(template))) {
                List<String> names = IntStream.range(0, workbook.getNumberOfSheets()).mapToObj(workbook::getSheetName).toList();
                assertEquals(List.of(template.sheetName(), "DM kho", "DM chỉ tiêu chất lượng", "DM kết luận"), names,
                        template.code());
            }
        }
    }

    @Test
    void fileMau_docLaiDuocVaTieuDeKhop() {
        for (QualityMonthlyTemplate template : QualityMonthlyTemplate.ALL) {
            QualityMonthlyTemplate t = resolved(template);
            ReadResult read = helper.read(template(template), t);
            assertTrue(read.headerErrors().isEmpty(), template.code() + ": " + read.headerErrors());
            assertEquals(t.sheetName(), read.sheetName());
            assertEquals(0, read.headerRowIndex());
            // 1 dòng ví dụ dùng mã thật của dòng đầu "DM kho".
            assertEquals(1, read.rows().size(), template.code());
            RawRow example = read.rows().get(0);
            assertEquals(t.importHeader().size() + 1, example.line(), "dòng Excel của dòng ví dụ");
            assertEquals("K1", example.cell(0).text());
            assertEquals("N1", example.cell(1).text());
        }
    }

    @Test
    void fileMau_dongViDuGaoCoGiaTriMau() {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        RawRow example = helper.read(template(QualityMonthlyTemplate.GAO), gao).rows().get(0);
        assertEquals("140", example.cell(2).text(), "BQ N2");
        assertEquals("99.8", example.cell(4).text(), "Nồng độ N2");
        assertEquals("0", example.cell(8).text(), "Mã màu sắc, mùi vị");
        assertEquals("0", example.cell(11).text(), "Kết luận");
        assertEquals("30/10/2026", example.cell(12).text(), "Thời điểm kiểm tra = ngày tải file");
        assertEquals("Nhập freetext", example.cell(13).text(), "Ghi chú");
    }

    @Test
    void fileMau_sheetDmKhoCoDongKhoVaTenHang() throws IOException {
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Sheet sheet = workbook.getSheet("DM kho");
            assertEquals("Mã ngăn/lô (nhập cột B sheet Gạo)", sheet.getRow(0).getCell(7).getStringCellValue());
            Row row = sheet.getRow(1);
            assertEquals("CC1", row.getCell(1).getStringCellValue());
            assertEquals("K1", row.getCell(5).getStringCellValue());
            assertEquals("N1", row.getCell(7).getStringCellValue());
            assertEquals("Ngăn", row.getCell(9).getStringCellValue(), "Cấp");
            assertEquals("Gạo tẻ hạt dài", row.getCell(10).getStringCellValue());
        }
    }

    // -------------------------------------------------------------------------------------------- đọc + kiểm tiêu đề

    @Test
    void doc_saiTieuDe_baoDungCotVaNhan() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        byte[] original = template(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(original)) {
            workbook.getSheet("Gạo").getRow(0).getCell(2).setCellValue("Lượng sai");
            workbook.getSheet("Gạo").getRow(0).getCell(13).setCellValue("");
            ReadResult read = helper.read(write(workbook), gao);
            assertEquals(2, read.headerErrors().size());
            QualityMonthlyExcelHelper.HeaderError first = read.headerErrors().get(0);
            assertEquals(1, first.line());
            assertEquals("C", first.column());
            assertEquals("Lượng (tấn)", first.expected());
            assertEquals("Lượng sai", first.actual());
            assertEquals("N", read.headerErrors().get(1).column());
            assertEquals("", read.headerErrors().get(1).actual());
            assertTrue(read.rows().isEmpty(), "sai tiêu đề thì không đọc dòng nào");
        }
    }

    @Test
    void doc_tieuDeSoPhanNhanTruocNgoacNhap_khongPhanBietHoaThuongVaDau() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Row header = workbook.getSheet("Gạo").getRow(0);
            // Cột L ("Kết luận (nhập mã ở sheet DM kết luận: …)") — người dùng bỏ phần trong ngoặc và viết hoa.
            header.getCell(11).setCellValue("KET LUAN");
            assertTrue(helper.read(write(workbook), gao).headerErrors().isEmpty());
        }
    }

    @Test
    void doc_khongCoSheetMaKho_nemLoiSheetNotFound() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            workbook.createSheet("Bảng khác").createRow(0).createCell(0).setCellValue("Cột A");
            ImportException e = assertThrows(ImportException.class,
                    () -> helper.read(write(workbook), resolved(QualityMonthlyTemplate.GAO)));
            assertEquals("qualityMonthly.import.sheetNotFound", e.getMessageKey());
        }
    }

    @Test
    void doc_khongPhaiFileExcel_nemLoiKhongDocDuoc() {
        ImportException e = assertThrows(ImportException.class,
                () -> helper.read("khong phai excel".getBytes(), resolved(QualityMonthlyTemplate.GAO)));
        assertEquals("qualityMonthly.import.file.unreadable", e.getMessageKey());
    }

    @Test
    void doc_chiCoTieuDe_nemLoiFileRong() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Sheet sheet = workbook.getSheet("Gạo");
            sheet.removeRow(sheet.getRow(3));
            ImportException e = assertThrows(ImportException.class, () -> helper.read(write(workbook), gao));
            assertEquals("qualityMonthly.import.file.empty", e.getMessageKey());
        }
    }

    @Test
    void doc_uuTienSheetTrungTenMau_roiSheetKhacCoMaKho() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Sheet other = workbook.createSheet("Khác");
            other.createRow(0).createCell(0).setCellValue("Mã Kho");
            workbook.setSheetOrder("Khác", 0);
            assertEquals("Gạo", helper.read(write(workbook), gao).sheetName());
        }
        // Không có sheet trùng tên mẫu: lấy sheet đầu tiên có ô "Mã Kho" ở cột A.
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            workbook.setSheetName(0, "Dữ liệu tháng 10");
            assertEquals("Dữ liệu tháng 10", helper.read(write(workbook), gao).sheetName());
        }
    }

    @Test
    void doc_timDongTieuDeTrong20DongDau() throws IOException {
        QualityMonthlyTemplate muoi = resolved(QualityMonthlyTemplate.MUOI);
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Muối");
            sheet.createRow(0).createCell(0).setCellValue("BÁO CÁO CHẤT LƯỢNG THÁNG 10");
            // Dòng tiêu đề thật bắt đầu ở dòng 3 (index 2): chép hai tầng tiêu đề của mẫu.
            for (int tier = 0; tier < muoi.importHeader().size(); tier++) {
                Row row = sheet.createRow(2 + tier);
                for (int c = 0; c < muoi.inputs().size(); c++) {
                    String label = muoi.importHeader().get(tier).get(c);
                    row.createCell(c).setCellValue(label == null ? "" : label);
                }
            }
            Row data = sheet.createRow(4);
            data.createCell(0).setCellValue("K1");
            data.createCell(1).setCellValue("N1");
            data.createCell(2).setCellValue(648.782);
            ReadResult read = helper.read(write(workbook), muoi);
            assertEquals(2, read.headerRowIndex());
            assertTrue(read.headerErrors().isEmpty(), read.headerErrors().toString());
            assertEquals(1, read.rows().size());
            assertEquals(5, read.rows().get(0).line());
            assertEquals("648.782", read.rows().get(0).cell(2).text());
        }
    }

    @Test
    void doc_oSoOChuOChuoiNgayExcel() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Row row = workbook.getSheet("Gạo").getRow(3);
            row.getCell(2).setCellValue(1040d);                      // ô số
            row.getCell(3).setCellValue("1,999.47");                 // chuỗi có dấu nhóm
            row.getCell(4).setCellValue("13,9");                     // dấu phẩy thập phân
            row.getCell(5).setCellValue("  -  ");                    // gạch ngang = không có giá trị (đọc như chữ)
            CreationHelper creation = workbook.getCreationHelper();
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(creation.createDataFormat().getFormat("dd/mm/yyyy"));
            row.getCell(12).setCellValue(java.sql.Date.valueOf(LocalDate.of(2026, 10, 7)));
            row.getCell(12).setCellStyle(dateStyle);
            row.getCell(11).setCellValue(1d);                        // mã 1 dạng số

            RawRow raw = helper.read(write(workbook), gao).rows().get(0);
            assertEquals("1040", raw.cell(2).text());
            assertEquals("1,999.47", raw.cell(3).text());
            assertEquals("13,9", raw.cell(4).text());
            assertEquals("-", raw.cell(5).text());
            assertEquals(LocalDate.of(2026, 10, 7), raw.cell(12).date());
            assertEquals("07/10/2026", raw.cell(12).text());
            assertEquals("1", raw.cell(11).text(), "ô số 1 thành chuỗi \"1\", không phải \"1.0\"");
        }
    }

    @Test
    void doc_oSoOCotNgayKhongDinhDangNgay_laSoSeriExcel() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            workbook.getSheet("Gạo").getRow(3).getCell(12).setCellValue(45000d);
            RawRow raw = helper.read(write(workbook), gao).rows().get(0);
            assertEquals(LocalDate.of(2023, 3, 15), raw.cell(12).date());
        }
    }

    @Test
    void doc_dongTrongBoQua_dongCoMotTrongHaiMaVanLaMotNganLo() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        try (Workbook workbook = open(template(QualityMonthlyTemplate.GAO))) {
            Sheet sheet = workbook.getSheet("Gạo");
            sheet.createRow(4).createCell(5).setCellValue("chỉ có ô lẻ");        // không có mã nào → bỏ qua
            sheet.createRow(5).createCell(0).setCellValue("K2");                  // chỉ có Mã Kho → vẫn là 1 dòng
            sheet.createRow(6).createCell(1).setCellValue("N7");                  // chỉ có Mã ngăn/lô → vẫn là 1 dòng
            List<RawRow> rows = helper.read(write(workbook), gao).rows();
            assertEquals(List.of(4, 6, 7), rows.stream().map(RawRow::line).toList());
        }
    }

    // -------------------------------------------------------------------------------------------- file kết quả

    @Test
    void ketQuaNhap_themCotGhiChuLoiSauCotCuoiVaGopDoc() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        byte[] result = helper.buildResult(template(QualityMonthlyTemplate.GAO), "Gạo", 0, gao.importHeader().size(),
                gao.inputs().size(), Map.of(3, "Thiếu Mã Màu sắc, mùi vị; BQ N2 không phải số"));
        try (Workbook workbook = open(result)) {
            Sheet sheet = workbook.getSheet("Gạo");
            int column = gao.inputs().size();
            assertEquals("Ghi chú lỗi", sheet.getRow(0).getCell(column).getStringCellValue());
            assertEquals("Thiếu Mã Màu sắc, mùi vị; BQ N2 không phải số", sheet.getRow(3).getCell(column).getStringCellValue());
            boolean merged = false;
            for (CellRangeAddress range : sheet.getMergedRegions()) {
                merged |= range.getFirstColumn() == column && range.getLastColumn() == column
                        && range.getFirstRow() == 0 && range.getLastRow() == 2;
            }
            assertTrue(merged, "tiêu đề Ghi chú lỗi gộp dọc qua 3 tầng");
            // Dữ liệu gốc giữ nguyên.
            assertEquals("K1", sheet.getRow(3).getCell(0).getStringCellValue());
        }
        // File kết quả vẫn đọc lại được (cột phụ nằm ngoài vùng của mẫu).
        assertTrue(helper.read(result, gao).headerErrors().isEmpty());
    }

    @Test
    void ketQuaNhap_tenFileTheoFileGoc() throws IOException {
        byte[] xlsx = template(QualityMonthlyTemplate.GAO);
        assertEquals("Ket-qua-nhap-du-lieu-t10.xlsx", QualityMonthlyExcelHelper.resultFileName("du-lieu-t10.xlsx", xlsx));
        assertEquals("Ket-qua-nhap-file.xlsx", QualityMonthlyExcelHelper.resultFileName("C:\\tai-lieu\\file.xlsx", xlsx));
        assertEquals("Ket-qua-nhap-file.xlsx", QualityMonthlyExcelHelper.resultFileName(null, xlsx));
        assertEquals("Ket-qua-nhap-a-b.xlsx", QualityMonthlyExcelHelper.resultFileName("a\"b.xlsx", xlsx).replace("a-b-", "a-b"));
        byte[] xls;
        try (HSSFWorkbook legacy = new HSSFWorkbook()) {
            legacy.createSheet("Gạo");
            xls = write(legacy);
        }
        assertEquals("Ket-qua-nhap-cu.xls", QualityMonthlyExcelHelper.resultFileName("cu.xls", xls));
    }

    @Test
    void isSupported_chiXlsxVaXls() {
        assertTrue(QualityMonthlyExcelHelper.isSupported("a.xlsx"));
        assertTrue(QualityMonthlyExcelHelper.isSupported("A.XLS"));
        assertFalse(QualityMonthlyExcelHelper.isSupported("a.csv"));
        assertFalse(QualityMonthlyExcelHelper.isSupported("a.pdf"));
        assertFalse(QualityMonthlyExcelHelper.isSupported("xlsx"));
        assertFalse(QualityMonthlyExcelHelper.isSupported(null));
    }

    // -------------------------------------------------------------------------------------------- xuất danh sách

    private static QualityMonthlyResultDto exportRow(Map<String, Object> cells) {
        QualityMonthlyResultDto dto = new QualityMonthlyResultDto();
        dto.setCells(cells);
        return dto;
    }

    @Test
    void xuat_tieuDeNhieuTangGopOVaDuLieuTheoCotLa() throws IOException {
        QualityMonthlyTemplate gao = resolved(QualityMonthlyTemplate.GAO);
        Map<String, Object> cells = new java.util.LinkedHashMap<>();
        cells.put("chiCuc", "Chi cục Hà Nội");
        cells.put("tenNganLo", "Ngăn 1");
        cells.put("maNganLo", "N1");
        cells.put("tong", new BigDecimal("200"));
        // Như assembler: dòng an toàn chỉ có ô An toàn, ô Không an toàn không có khoá.
        cells.put("anToan", new BigDecimal("200"));
        cells.put("N2_CONC", new BigDecimal("99.8"));
        cells.put("COLOR_TASTE_CODE_NAME", "Đạt chỉ tiêu");
        cells.put("CHECK_DATE", "2026-10-07");
        cells.put("ngayXuat", "08/10/2026, 20/10/2026");
        cells.put("luongXuat", new BigDecimal("43"));

        byte[] file = helper.export(gao, List.of(exportRow(cells), exportRow(Map.of("chiCuc", "Chi cục 2"))),
                QualityMonthlyExcelHelper.exportSheetName(gao, 10, 2026));
        try (Workbook workbook = open(file)) {
            Sheet sheet = workbook.getSheet("Gạo T10-2026");
            assertEquals("TT", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("Chi cục", sheet.getRow(0).getCell(1).getStringCellValue());
            assertEquals("Tổng số lượng bảo quản (tấn)", sheet.getRow(0).getCell(6).getStringCellValue());
            assertEquals("Tổng", sheet.getRow(1).getCell(6).getStringCellValue());
            assertEquals("An toàn", sheet.getRow(1).getCell(7).getStringCellValue());
            assertEquals("Không an toàn", sheet.getRow(1).getCell(8).getStringCellValue());
            assertEquals("Màu sắc, mùi vị", sheet.getRow(2).getCell(15).getStringCellValue());
            // TT gộp dọc qua 3 tầng; nhóm "Tổng số lượng bảo quản" gộp ngang 3 cột.
            List<String> merges = IntStream.range(0, sheet.getNumMergedRegions())
                    .mapToObj(i -> sheet.getMergedRegion(i).formatAsString()).collect(Collectors.toList());
            assertTrue(merges.contains("A1:A3"), merges.toString());
            assertTrue(merges.contains("G1:I1"), merges.toString());

            Row first = sheet.getRow(3);
            assertEquals(1d, first.getCell(0).getNumericCellValue());
            assertEquals("Chi cục Hà Nội", first.getCell(1).getStringCellValue());
            assertEquals("Ngăn 1 (N1)", first.getCell(4).getStringCellValue(), "tên ngăn/lô kèm mã trong ngoặc");
            assertEquals(200d, first.getCell(6).getNumericCellValue());
            assertEquals("#,##0.00", first.getCell(6).getCellStyle().getDataFormatString());
            assertEquals(200d, first.getCell(7).getNumericCellValue(), "An toàn = Tổng");
            assertEquals("", first.getCell(8).getStringCellValue(), "Không an toàn: ô còn lại để trống, không báo lỗi");
            assertEquals(99.8d, first.getCell(11).getNumericCellValue());
            assertEquals("Đạt chỉ tiêu", first.getCell(15).getStringCellValue());
            assertEquals("07/10/2026", first.getCell(19).getStringCellValue(), "ngày kiểm tra dd/mm/yyyy");
            assertEquals("08/10/2026, 20/10/2026", first.getCell(20).getStringCellValue());
            assertEquals(43d, first.getCell(21).getNumericCellValue());
            assertEquals(2d, sheet.getRow(4).getCell(0).getNumericCellValue());
            assertEquals("", sheet.getRow(4).getCell(2).getStringCellValue(), "ô trống để trống");
        }
    }

    @Test
    void xuat_tieuDeThocVaMuoiDatDungCotLa() throws IOException {
        for (QualityMonthlyTemplate template : List.of(QualityMonthlyTemplate.THOC, QualityMonthlyTemplate.MUOI)) {
            QualityMonthlyTemplate t = resolved(template);
            byte[] file = helper.export(t, List.of(exportRow(Map.of("chiCuc", "Chi cục"))), t.sheetName() + " T10-2026");
            try (Workbook workbook = open(file)) {
                Sheet sheet = workbook.getSheetAt(0);
                int tiers = t.tableHeader().size();
                // Mọi cột lá có nhãn ở tầng cuối hoặc được gộp từ tầng trên: không ô tiêu đề nào bị bỏ trống.
                for (int r = 0; r < tiers; r++) {
                    for (int c = 0; c <= t.tableColumns().size(); c++) {
                        assertTrue(sheet.getRow(r).getCell(c) != null, template.code() + " thiếu ô (" + r + "," + c + ")");
                    }
                }
                assertEquals(t.tableColumns().size() + 1, sheet.getRow(0).getLastCellNum());
                assertEquals(1d, sheet.getRow(tiers).getCell(0).getNumericCellValue());
            }
        }
    }

    @Test
    void tenFileXuatVaTenSheet() {
        assertEquals("Import-bao-cao-chat-luong-Gao-te-T10-2026.xlsx", QualityMonthlyExcelHelper.exportFileName("Gạo tẻ", 10, 2026));
        assertEquals("Import-bao-cao-chat-luong-Thoc-te-T03-2026.xlsx", QualityMonthlyExcelHelper.exportFileName("Thóc tẻ", 3, 2026));
        assertEquals("Import-bao-cao-chat-luong-Muoi-an-T12-2025.xlsx", QualityMonthlyExcelHelper.exportFileName("Muối ăn", 12, 2025));
        assertEquals("Muối T03-2026", QualityMonthlyExcelHelper.exportSheetName(QualityMonthlyTemplate.MUOI, 3, 2026));
        assertEquals("#,##0.#####", QualityMonthlyExcelHelper.numberFormat(null));
        assertEquals("#,##0.00", QualityMonthlyExcelHelper.numberFormat(2));
        assertEquals("#,##0.000", QualityMonthlyExcelHelper.numberFormat(3));
        assertEquals("#,##0", QualityMonthlyExcelHelper.numberFormat(0));
    }
}
