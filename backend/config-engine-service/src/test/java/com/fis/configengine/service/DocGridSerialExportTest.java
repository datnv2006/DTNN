package com.fis.configengine.service;

import com.fis.configengine.service.DocGridSerialService.ExportRow;
import com.fis.core.helper.MessageHelper;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Tải xuống serial đã lưu của phiếu Xuất hàng theo serial (md xuat-hang-theo-serial.md:57, checklist 9.3): 4 cột như file mẫu. */
class DocGridSerialExportTest {

    private final DocGridSerialService service = new DocGridSerialService(mock(MessageHelper.class));

    private Sheet sheetOf(byte[] file) throws IOException {
        try (Workbook wb = new XSSFWorkbook(new ByteArrayInputStream(file))) {
            return new XSSFWorkbook(new ByteArrayInputStream(file)).getSheetAt(0);
        }
    }

    @Test
    void headerIsTheFourColumnsOfTheImportTemplate() throws IOException {
        Sheet sheet = sheetOf(service.exportFile(List.of()));

        assertThat(sheet.getLastRowNum()).isZero();
        assertThat(sheet.getRow(0).getLastCellNum()).isEqualTo((short) 4);
        assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("Số serial");
        assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Mã hàng hóa");
        assertThat(sheet.getRow(0).getCell(2).getStringCellValue()).isEqualTo("Mã ngăn kho");
        assertThat(sheet.getRow(0).getCell(3).getStringCellValue()).isEqualTo("Mã lô kho");
    }

    @Test
    void oneRowPerSerialInGivenOrderWithBlankForMissingCodes() throws IOException {
        Sheet sheet = sheetOf(service.exportFile(List.of(
                new ExportRow("SN-001", "VT01", "NK-01", "LK-01"),
                new ExportRow("SN-002", null, null, null))));

        assertThat(sheet.getLastRowNum()).isEqualTo(2);
        assertThat(sheet.getRow(1).getCell(0).getStringCellValue()).isEqualTo("SN-001");
        assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("VT01");
        assertThat(sheet.getRow(1).getCell(2).getStringCellValue()).isEqualTo("NK-01");
        assertThat(sheet.getRow(1).getCell(3).getStringCellValue()).isEqualTo("LK-01");
        assertThat(sheet.getRow(2).getCell(0).getStringCellValue()).isEqualTo("SN-002");
        assertThat(sheet.getRow(2).getCell(1).getStringCellValue()).isEmpty();
        assertThat(sheet.getRow(2).getCell(3).getStringCellValue()).isEmpty();
    }
}
