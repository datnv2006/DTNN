package com.fis.inventory.service.impl;

import com.fis.inventory.service.impl.OpeningStockExcelHelper.ImportColumn;
import com.fis.inventory.service.impl.OpeningStockExcelHelper.ImportException;
import com.fis.inventory.service.impl.OpeningStockExcelHelper.ImportRow;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Định dạng file màn Tồn kho ban đầu Bộ/Ngành: file mẫu, đọc file nhập theo nhãn cột, file "kết quả nhập". */
class OpeningStockExcelHelperTest {

    private final OpeningStockExcelHelper helper = new OpeningStockExcelHelper();

    @Test
    @DisplayName("File mẫu: sheet Mau 8 cột (bắt buộc có (*)) + 4 sheet tham chiếu đúng tên đặc tả")
    void template() throws Exception {
        byte[] bytes = helper.buildTemplate(
                List.<String[]>of(new String[]{"BQP", "Bộ Quốc phòng"}),
                List.<String[]>of(new String[]{"LT", "Lương thực"}),
                List.<String[]>of(new String[]{"G01", "Gạo tẻ", "LT", "Lương thực"}),
                List.<String[]>of(new String[]{"K01", "Kho 1", "Bộ Quốc phòng"}));
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertThat(wb.getNumberOfSheets()).isEqualTo(5);
            assertThat(wb.getSheetName(0)).isEqualTo("Mau");
            assertThat(wb.getSheet("Bo-Nganh")).isNotNull();
            assertThat(wb.getSheet("Danh-muc-hang-DTQG")).isNotNull();
            assertThat(wb.getSheet("Ten-hang").getRow(1).getCell(1).getStringCellValue()).isEqualTo("Gạo tẻ");
            assertThat(wb.getSheet("Kho-du-tru").getRow(0).getCell(2).getStringCellValue()).isEqualTo("Kho cha");
            Row header = wb.getSheet("Mau").getRow(0);
            assertThat(header.getLastCellNum()).isEqualTo((short) 8);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Bộ/Ngành (*)");
            assertThat(header.getCell(7).getStringCellValue()).isEqualTo("Ghi chú");
        }
        // File mẫu trống dữ liệu đọc lại không lỗi tiêu đề
        assertThat(helper.read(bytes)).isEmpty();
    }

    @Test
    @DisplayName("Đọc theo nhãn (đảo cột, không (*)), ô ngày Excel → dd/MM/yyyy, số nguyên giữ nguyên, số lẻ dùng dấu phẩy, cột lạ bỏ qua")
    void readByLabel() throws Exception {
        byte[] file = workbook(wb -> {
            Sheet s = wb.createSheet("Mau");
            Row h = s.createRow(0);
            String[] headers = {"Mã hàng", "Bộ/Ngành (*)", "Thời điểm chốt tồn kho", "Mã Danh mục hàng", "Số tồn kho",
                    "Đơn giá (đồng)", "Mã Kho dự trữ", "Cột lạ"};
            for (int i = 0; i < headers.length; i++) {
                h.createCell(i).setCellValue(headers[i]);
            }
            CellStyle dateStyle = wb.createCellStyle();
            dateStyle.setDataFormat(wb.createDataFormat().getFormat("dd/mm/yyyy"));
            Row r = s.createRow(1);
            r.createCell(0).setCellValue("0101");
            r.createCell(1).setCellValue("BQP");
            r.createCell(2).setCellValue(LocalDate.of(2026, 10, 25));
            r.getCell(2).setCellStyle(dateStyle);
            r.createCell(3).setCellValue("LT");
            r.createCell(4).setCellValue(1500);
            r.createCell(5).setCellValue(12.5);
            r.createCell(6).setCellValue("K01");
            r.createCell(7).setCellValue("bỏ qua");
            s.createRow(2); // dòng trống bị bỏ
        });

        List<ImportRow> rows = helper.read(file);

        assertThat(rows).hasSize(1);
        ImportRow row = rows.get(0);
        assertThat(row.line()).isEqualTo(1);
        assertThat(row.cell(ImportColumn.GOODS_CODE)).isEqualTo("0101");
        assertThat(row.cell(ImportColumn.MINISTRY)).isEqualTo("BQP");
        assertThat(row.cell(ImportColumn.OPENING_DATE)).isEqualTo("25/10/2026");
        assertThat(row.cell(ImportColumn.QTY)).isEqualTo("1500");
        assertThat(row.cell(ImportColumn.UNIT_PRICE)).isEqualTo("12,5");
        assertThat(row.cell(ImportColumn.NOTE)).isEmpty();
    }

    @Test
    @DisplayName("Thiếu cột bắt buộc → ImportException kèm tên cột thiếu")
    void missingRequiredColumn() throws Exception {
        byte[] file = workbook(wb -> {
            Row h = wb.createSheet("Mau").createRow(0);
            h.createCell(0).setCellValue("Bộ/Ngành");
        });
        assertThatThrownBy(() -> helper.read(file))
                .isInstanceOf(ImportException.class)
                .satisfies(e -> {
                    ImportException ex = (ImportException) e;
                    assertThat(ex.getMessageKey()).isEqualTo("openingStock.import.header.missing");
                    assertThat((String) ex.getArgs()[0]).contains("Mã hàng").doesNotContain("Bộ/Ngành");
                });
    }

    @Test
    @DisplayName("File kết quả: giữ dữ liệu gốc, thêm cột 'Ghi chú lỗi' cuối, dòng nhập được để trống")
    void resultFile() throws Exception {
        byte[] file = workbook(wb -> {
            Sheet s = wb.createSheet("Mau");
            s.createRow(0).createCell(0).setCellValue("Bộ/Ngành");
            s.createRow(1).createCell(0).setCellValue("BQP");
            s.createRow(2).createCell(0).setCellValue("XXX");
        });

        byte[] result = helper.buildResult(file, Map.of(2, "Bộ/Ngành \"XXX\" không có trong danh sách"));

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(result))) {
            Sheet s = wb.getSheet("Mau");
            assertThat(s.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Ghi chú lỗi");
            assertThat(s.getRow(1).getCell(0).getStringCellValue()).isEqualTo("BQP");
            assertThat(s.getRow(1).getCell(1)).isNull();
            assertThat(s.getRow(2).getCell(1).getStringCellValue()).contains("XXX");
        }
        assertThat(OpeningStockExcelHelper.resultFileName(file)).endsWith(".xlsx");
    }

    private interface WorkbookWriter {
        void write(Workbook wb);
    }

    private static byte[] workbook(WorkbookWriter writer) throws Exception {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            writer.write(wb);
            wb.write(out);
            return out.toByteArray();
        }
    }
}
