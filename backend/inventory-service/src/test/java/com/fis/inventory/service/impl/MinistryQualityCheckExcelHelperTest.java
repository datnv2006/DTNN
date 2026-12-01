package com.fis.inventory.service.impl;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class MinistryQualityCheckExcelHelperTest {

    private final MinistryQualityCheckExcelHelper helper = new MinistryQualityCheckExcelHelper();

    @Test
    void templateContainsInputAndFiveReferenceSheets() throws Exception {
        var references = new MinistryQualityCheckExcelHelper.ReferenceSheets(
                List.of(List.of("BCA", "Bộ Công an")),
                List.of(List.of("BCA", "01", "Lương thực")),
                List.of(List.of("01", "G01", "Gạo", "kg")),
                List.of(List.of("BCA", "K01", "Kho 1")),
                List.of(List.of("0", "Kiểm tra định kỳ")));

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(helper.buildTemplate(references)))) {
            assertThat(workbook.getNumberOfSheets()).isEqualTo(6);
            assertThat(workbook.getSheet("Mau")).isNotNull();
            assertThat(workbook.getSheet("Bo-Nganh")).isNotNull();
            assertThat(workbook.getSheet("Danh-muc-hang-DTQG")).isNotNull();
            assertThat(workbook.getSheet("Ten-hang")).isNotNull();
            assertThat(workbook.getSheet("Kho-du-tru")).isNotNull();
            assertThat(workbook.getSheet("Loai-Kiem-Tra")).isNotNull();
            Row header = workbook.getSheet("Mau").getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("Bộ/Ngành (*)");
            assertThat(header.getCell(9).getStringCellValue()).isEqualTo("Mô tả trạng thái");
            assertThat(header.getCell(10).getStringCellValue()).isEqualTo("Ghi chú");
        }
    }

    @Test
    void readsDateCellsAndAddsErrorColumnWithoutChangingInputValues() throws Exception {
        byte[] source = inputWorkbook();
        MockMultipartFile file = new MockMultipartFile(
                "file", "input.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", source);

        var rows = helper.read(file);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get(MinistryQualityCheckExcelHelper.Column.MINISTRY_CODE)).isEqualTo("BCA");
        assertThat(rows.get(0).get(MinistryQualityCheckExcelHelper.Column.CHECK_DATE))
                .isEqualTo(LocalDate.now().toString());

        byte[] output = helper.appendErrors(file, Map.of(2, "Dòng 2: lỗi thử"));
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(output))) {
            Sheet sheet = workbook.getSheet("Mau");
            assertThat(sheet.getRow(0).getCell(11).getStringCellValue()).isEqualTo("Ghi chú lỗi");
            assertThat(sheet.getRow(1).getCell(11).getStringCellValue()).isEqualTo("Dòng 2: lỗi thử");
            assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("BCA");
        }
    }

    @Test
    void acceptsOnlyTheSupportedDateTextFormats() {
        assertThat(MinistryQualityCheckExcelHelper.parseDate("29/10/2026"))
                .isEqualTo(LocalDate.of(2026, 10, 29));
        assertThat(MinistryQualityCheckExcelHelper.parseDate("2026-10-29"))
                .isEqualTo(LocalDate.of(2026, 10, 29));
        org.assertj.core.api.Assertions.assertThatIllegalArgumentException()
                .isThrownBy(() -> MinistryQualityCheckExcelHelper.parseDate("31/02/2026"));
    }

    private byte[] inputWorkbook() throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Mau");
            String[] headers = {
                    "Bộ/Ngành (*)", "Mã Danh mục hàng (*)", "Mã hàng (*)", "Mã Kho dự trữ (*)",
                    "Loại kiểm tra chất lượng (*)", "Ngày kiểm tra (*)", "Người kiểm tra (*)",
                    "Số biên bản kiểm tra (*)", "Kết quả kiểm tra (*)", "Mô tả trạng thái", "Ghi chú"
            };
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            Row row = sheet.createRow(1);
            String[] values = {"BCA", "01", "G01", "K01", "0", "", "Nguyễn Văn A",
                    "BB-01", "Đạt", "", "Ghi chú"};
            for (int i = 0; i < values.length; i++) {
                row.createCell(i).setCellValue(values[i]);
            }
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            row.getCell(5).setCellValue(java.sql.Date.valueOf(LocalDate.now()));
            row.getCell(5).setCellStyle(dateStyle);
            workbook.write(output);
            return output.toByteArray();
        }
    }
}
