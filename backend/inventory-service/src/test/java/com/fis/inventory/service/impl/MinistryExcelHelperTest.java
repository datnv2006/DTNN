package com.fis.inventory.service.impl;

import com.fis.inventory.service.MinistryCatalogService;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class MinistryExcelHelperTest {

    private final MinistryExcelHelper excel = new MinistryExcelHelper(mock(MinistryCatalogService.class), null,
            null, null, TestMessages.vi());

    @Test
    void resultFileTurnsUserFormulaCellsIntoPlainTextThatIsNotEvaluated() throws IOException {
        try (Workbook book = new XSSFWorkbook()) {
            Sheet sheet = book.createSheet("Mau");
            sheet.createRow(0).createCell(0).setCellValue("Bộ/Ngành (*)");
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("BQP");
            row.createCell(1).setCellFormula("1+1");
            row.createCell(2).setCellFormula("HYPERLINK(\"http://evil\",\"x\")");

            byte[] result = excel.withErrors(book, Map.of(1, "lỗi"));

            try (Workbook out = new XSSFWorkbook(new ByteArrayInputStream(result))) {
                Row r = out.getSheetAt(0).getRow(1);
                for (int c = 1; c <= 2; c++) {
                    Cell cell = r.getCell(c);
                    assertEquals(CellType.STRING, cell.getCellType());
                }
                assertEquals("=1+1", r.getCell(1).getStringCellValue());
                assertEquals("=HYPERLINK(\"http://evil\",\"x\")", r.getCell(2).getStringCellValue());
                assertEquals("lỗi", r.getCell(MinistryExcelHelper.TEMPLATE_COLUMNS).getStringCellValue());
            }
        }
    }

    @Test
    void listExportKeepsDataVerbatimWithoutApostrophePrefixAndStreamsRows() throws IOException {
        MinistryExcelHelper.ListRow row = new MinistryExcelHelper.ListRow("=Bộ", LocalDate.of(2026, 10, 1), "+Mua",
                "@DM", "-Hàng", "kg", null, null, null, "Kho", "=1+1", null, null, null, null);

        byte[] bytes = excel.exportList(MinistryDirection.IMPORT, List.of(row));

        try (Workbook out = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Row r = out.getSheetAt(0).getRow(1);
            assertEquals("=Bộ", r.getCell(1).getStringCellValue());
            assertEquals("+Mua", r.getCell(3).getStringCellValue());
            assertEquals("=1+1", r.getCell(11).getStringCellValue());
            assertEquals(CellType.STRING, r.getCell(11).getCellType());
            assertEquals("01/10/2026", r.getCell(2).getStringCellValue());
        }
    }
}
