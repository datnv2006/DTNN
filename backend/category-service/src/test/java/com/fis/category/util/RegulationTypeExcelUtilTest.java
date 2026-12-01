package com.fis.category.util;

import com.fis.category.entity.RegulationType;
import com.fis.category.enums.StandardType;
import com.fis.core.helper.MessageHelper;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
@DisplayName("RegulationType Excel Util Unit Tests")
class RegulationTypeExcelUtilTest {

    @Mock
    private MessageHelper messageHelper;

    private RegulationTypeExcelUtil excelUtil;

    @BeforeEach
    void setUp() {
        lenient().when(messageHelper.getMessage(anyString())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(messageHelper.getMessage(anyString(), any(Object[].class))).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(messageHelper.getMessage(anyString(), any())).thenAnswer(invocation -> invocation.getArgument(0));
        excelUtil = new RegulationTypeExcelUtil(messageHelper);
    }

    @Test
    @DisplayName("Should export data with code to name mapping")
    void testExportDataWithMapping() throws IOException {
        // Given
        List<RegulationType> data = Arrays.asList(
                createRegulationType("RT_0001", "QCVN", "BTC", "Quy chuẩn 1"),
                createRegulationType("RT_0002", "TCVN", "BYT", "Tiêu chuẩn 2")
        );

        Map<String, String> codeToNameMapping = new HashMap<>();
        codeToNameMapping.put("BTC", "Bộ Tài chính");
        codeToNameMapping.put("BYT", "Bộ Y tế");

        // When
        byte[] result = excelUtil.exportData(data, codeToNameMapping);

        // Then
        assertNotNull(result);
        assertTrue(result.length > 0);

        // Verify Excel content
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result))) {
            Sheet sheet = workbook.getSheetAt(0);
            assertNotNull(sheet);

            // Check title row (row 0)
            Row titleRow = sheet.getRow(0);
            assertEquals("Danh mục QCVN – TCVN", titleRow.getCell(0).getStringCellValue());

            // Check header row (row 1)
            Row headerRow = sheet.getRow(1);
            assertEquals("Mã tài liệu", headerRow.getCell(0).getStringCellValue());
            assertEquals("Loại hàng áp dụng", headerRow.getCell(4).getStringCellValue());
            assertEquals("Cơ quan ban hành", headerRow.getCell(5).getStringCellValue());

            // Check data row 1 (row 2) - should show NAME not CODE
            Row dataRow1 = sheet.getRow(2);
            assertEquals("RT_0001", dataRow1.getCell(0).getStringCellValue());
            assertEquals("Test Goods", dataRow1.getCell(4).getStringCellValue());
            assertEquals("Bộ Tài chính", dataRow1.getCell(5).getStringCellValue());

            // Check data row 2 (row 3)
            Row dataRow2 = sheet.getRow(3);
            assertEquals("RT_0002", dataRow2.getCell(0).getStringCellValue());
            assertEquals("Test Goods", dataRow2.getCell(4).getStringCellValue());
            assertEquals("Bộ Y tế", dataRow2.getCell(5).getStringCellValue());
        }
    }

    @Test
    @DisplayName("Should export data without mapping (fallback to code)")
    void testExportDataWithoutMapping() throws IOException {
        // Given
        List<RegulationType> data = Arrays.asList(
                createRegulationType("RT_0001", "QCVN", "BTC", "Quy chuẩn 1")
        );

        // When - No mapping provided
        byte[] result = excelUtil.exportData(data, null);

        // Then
        assertNotNull(result);
        assertTrue(result.length > 0);

        // Verify Excel content shows CODE when no mapping
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row dataRow = sheet.getRow(2);
            assertEquals("BTC", dataRow.getCell(5).getStringCellValue());
        }
    }

    @Test
    @DisplayName("Should parse import file with name to code mapping")
    void testParseImportFileWithMapping() throws IOException {
        // Given
        Map<String, String> nameToCodeMapping = new HashMap<>();
        nameToCodeMapping.put("Bộ Tài chính", "BTC");
        nameToCodeMapping.put("Bộ Y tế", "BYT");

        byte[] excelBytes = createSampleExcelFile();

        // When
        Map<String, Object> parseResult = excelUtil.parseImportFile(
                new ByteArrayInputStream(excelBytes),
                nameToCodeMapping
        );

        // Then
        assertNotNull(parseResult);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) parseResult.get("rows");

        assertNotNull(rows);
        assertFalse(rows.isEmpty());

        // Should map "Bộ Tài chính" → "BTC"
        Map<String, Object> firstRow = rows.get(0);
        assertEquals("BTC", firstRow.get("issuerCode"));
    }

    @Test
    @DisplayName("Should handle import with code (not name)")
    void testParseImportFileWithCode() throws IOException {
        // Given
        Map<String, String> nameToCodeMapping = new HashMap<>();
        nameToCodeMapping.put("Bộ Tài chính", "BTC");

        byte[] excelBytes = createSampleExcelFileWithCode();

        // When
        Map<String, Object> parseResult = excelUtil.parseImportFile(
                new ByteArrayInputStream(excelBytes),
                nameToCodeMapping
        );

        // Then
        assertNotNull(parseResult);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) parseResult.get("rows");

        assertNotNull(rows);
        assertFalse(rows.isEmpty());

        // Should keep "BTC" as-is
        Map<String, Object> firstRow = rows.get(0);
        assertEquals("BTC", firstRow.get("issuerCode"));
    }

    @Test
    @DisplayName("Should record error when validation fails during parse")
    void testParseImportFileValidationError() throws IOException {
        // Given
        byte[] invalidExcelBytes = createInvalidExcelFile();

        // When
        Map<String, Object> parseResult = excelUtil.parseImportFile(
                new ByteArrayInputStream(invalidExcelBytes),
                new HashMap<>()
        );

        // Then
        assertNotNull(parseResult);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> errors = (List<Map<String, Object>>) parseResult.get("errors");

        assertNotNull(errors);
        assertFalse(errors.isEmpty());
        assertEquals(1, errors.size());
        assertEquals(2, errors.get(0).get("row"));
    }

    @Test
    @DisplayName("Should generate template with correct headers and reference sheets")
    void testGenerateTemplate() throws IOException {
        // When
        byte[] result = excelUtil.generateTemplate();

        // Then
        assertNotNull(result);
        assertTrue(result.length > 0);

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(result))) {
            assertEquals(4, workbook.getNumberOfSheets());
            assertEquals("QCVN-TCVN", workbook.getSheetAt(0).getSheetName());
            assertEquals("DM Loại tài liệu", workbook.getSheetAt(1).getSheetName());
            assertEquals("DM Cơ quan ban hành", workbook.getSheetAt(2).getSheetName());
            assertEquals("DM Đơn vị ban hành", workbook.getSheetAt(3).getSheetName());

            Sheet sheet = workbook.getSheetAt(0);
            Row headerRow = sheet.getRow(0);

            assertEquals("Mã tài liệu (*)", headerRow.getCell(0).getStringCellValue());
            assertEquals("Mã loại tài liệu (*)", headerRow.getCell(1).getStringCellValue());
            assertEquals("Loại tài liệu (Khác)", headerRow.getCell(2).getStringCellValue());
            assertEquals("Số/Ký hiệu (*)", headerRow.getCell(3).getStringCellValue());
            assertEquals("Mã cơ quan ban hành (*)", headerRow.getCell(4).getStringCellValue());
            assertEquals("Tên văn bản (*)", headerRow.getCell(5).getStringCellValue());
            assertEquals("Mã loại hàng áp dụng", headerRow.getCell(6).getStringCellValue());
            assertEquals("Ngày ban hành (*)", headerRow.getCell(7).getStringCellValue());
            assertEquals("Ngày có hiệu lực (*)", headerRow.getCell(8).getStringCellValue());
            assertEquals("Số thông tư", headerRow.getCell(9).getStringCellValue());
            assertEquals("Ngày hiệu lực TT", headerRow.getCell(10).getStringCellValue());
            assertEquals("Mã đơn vị ban hành", headerRow.getCell(11).getStringCellValue());
            assertEquals("Ghi chú", headerRow.getCell(12).getStringCellValue());

            // Check instruction row (row 1)
            Row instructionRow = sheet.getRow(1);
            assertTrue(instructionRow.getCell(0).getStringCellValue().contains("Người dùng tự nhập"));

            // Check sample row (row 2)
            Row sampleRow = sheet.getRow(2);
            assertEquals("BTC", sampleRow.getCell(4).getStringCellValue());
        }
    }

    @Test
    @DisplayName("TC_DM_QCVNTCVN_0072: Should throw validation exception when required column DocName is missing")
    void testMissingRequiredColumnDocNameThrowsException() throws IOException {
        // Given: file missing "Tên văn bản*"
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Data");
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Mã tài liệu (*)");
            headerRow.createCell(1).setCellValue("Mã loại tài liệu (*)");
            headerRow.createCell(2).setCellValue("Số/Ký hiệu (*)");
            headerRow.createCell(3).setCellValue("Mã cơ quan ban hành (*)");
            // Missing Tên văn bản!
            headerRow.createCell(4).setCellValue("Ngày ban hành (*)");
            headerRow.createCell(5).setCellValue("Ngày có hiệu lực (*)");

            Row dataRow = sheet.createRow(1);
            dataRow.createCell(0).setCellValue("QCVN_RT29_03");
            dataRow.createCell(1).setCellValue("QCVN");
            dataRow.createCell(2).setCellValue("QCVN 03:2026/BCT");
            dataRow.createCell(3).setCellValue("Bộ Công Thương");
            dataRow.createCell(4).setCellValue("01/03/2024");
            dataRow.createCell(5).setCellValue("01/04/2024");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            byte[] bytes = baos.toByteArray();

            // When & Then
            jakarta.validation.ValidationException ex = assertThrows(
                    jakarta.validation.ValidationException.class,
                    () -> excelUtil.parseImportFile(new ByteArrayInputStream(bytes), new HashMap<>())
            );
            assertTrue(ex.getMessage().contains("Tên văn bản") || ex.getMessage().contains("missingRequiredColumns"));
        }
    }

    @Test
    @DisplayName("Should skip instruction row when parsing template import file")
    void testParseImportFileWithInstructionRow() throws IOException {
        byte[] templateBytes = excelUtil.generateTemplate();
        Map<String, String> issuerMapping = new HashMap<>();
        issuerMapping.put("BTC", "BTC");
        issuerMapping.put("Bộ Tài chính", "BTC");

        Map<String, Object> parseResult = excelUtil.parseImportFile(
                new ByteArrayInputStream(templateBytes),
                issuerMapping
        );

        assertNotNull(parseResult);
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) parseResult.get("rows");
        assertNotNull(rows);
        // Only 1 data row parsed (instruction row skipped)
        assertEquals(1, rows.size());
        assertEquals("QCVN_0100", rows.get(0).get("docCode"));
    }

    // Helper methods
    private RegulationType createRegulationType(String docCode, String standardType,
                                                String issuerCode, String docName) {
        RegulationType rt = new RegulationType();
        rt.setDocCode(docCode);
        rt.setStandardType(StandardType.fromString(standardType, messageHelper));
        rt.setSymbol("01:2023/" + issuerCode);
        rt.setDocName(docName);
        rt.setGoodClassName("Test Goods");
        rt.setIssuerCode(issuerCode);
        rt.setIssuedDate(LocalDateTime.of(2023, 1, 15, 0, 0));
        rt.setEffectiveDate(LocalDateTime.of(2023, 6, 15, 0, 0));
        rt.setStatus(1);
        rt.setNote("Test note");
        return rt;
    }

    private byte[] createSampleExcelFile() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Data");

            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Mã văn bản");
            headerRow.createCell(1).setCellValue("Loại tài liệu*");
            headerRow.createCell(2).setCellValue("Ký hiệu*");
            headerRow.createCell(3).setCellValue("Tên văn bản*");
            headerRow.createCell(4).setCellValue("Loại hàng áp dụng*");
            headerRow.createCell(5).setCellValue("Cơ quan ban hành*");
            headerRow.createCell(6).setCellValue("Ngày ban hành (dd/MM/yyyy)");
            headerRow.createCell(7).setCellValue("Ngày có hiệu lực (dd/MM/yyyy)");
            headerRow.createCell(8).setCellValue("Ghi chú");

            Row dataRow = sheet.createRow(1);
            dataRow.createCell(0).setCellValue("RT_TEST_001");
            dataRow.createCell(1).setCellValue("QCVN");
            dataRow.createCell(2).setCellValue("01:2023/BTC");
            dataRow.createCell(3).setCellValue("Test Document");
            dataRow.createCell(4).setCellValue("Test Goods");
            dataRow.createCell(5).setCellValue("Bộ Tài chính");
            dataRow.createCell(6).setCellValue("15/01/2023");
            dataRow.createCell(7).setCellValue("15/06/2023");
            dataRow.createCell(8).setCellValue("Test note");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            return baos.toByteArray();
        }
    }

    private byte[] createSampleExcelFileWithCode() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Data");

            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Mã văn bản");
            headerRow.createCell(1).setCellValue("Loại tài liệu*");
            headerRow.createCell(2).setCellValue("Ký hiệu*");
            headerRow.createCell(3).setCellValue("Tên văn bản*");
            headerRow.createCell(4).setCellValue("Loại hàng áp dụng*");
            headerRow.createCell(5).setCellValue("Cơ quan ban hành*");
            headerRow.createCell(6).setCellValue("Ngày ban hành (dd/MM/yyyy)");
            headerRow.createCell(7).setCellValue("Ngày có hiệu lực (dd/MM/yyyy)");
            headerRow.createCell(8).setCellValue("Ghi chú");

            Row dataRow = sheet.createRow(1);
            dataRow.createCell(0).setCellValue("RT_TEST_001");
            dataRow.createCell(1).setCellValue("QCVN");
            dataRow.createCell(2).setCellValue("01:2023/BTC");
            dataRow.createCell(3).setCellValue("Test Document");
            dataRow.createCell(4).setCellValue("Test Goods");
            dataRow.createCell(5).setCellValue("BTC");
            dataRow.createCell(6).setCellValue("15/01/2023");
            dataRow.createCell(7).setCellValue("15/06/2023");
            dataRow.createCell(8).setCellValue("Test note");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            return baos.toByteArray();
        }
    }

    private byte[] createInvalidExcelFile() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Data");

            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Mã văn bản");
            headerRow.createCell(1).setCellValue("Loại tài liệu*");
            headerRow.createCell(2).setCellValue("Ký hiệu*");
            headerRow.createCell(3).setCellValue("Tên văn bản*");
            headerRow.createCell(4).setCellValue("Cơ quan ban hành*");
            headerRow.createCell(5).setCellValue("Ngày ban hành (dd/MM/yyyy)");
            headerRow.createCell(6).setCellValue("Ngày có hiệu lực (dd/MM/yyyy)");

            // Row missing required fields (e.g. StandardType)
            Row dataRow = sheet.createRow(1);
            dataRow.createCell(0).setCellValue("RT_TEST_001");
            dataRow.createCell(1).setCellValue(""); // Missing StandardType -> throws row validation exception
            dataRow.createCell(2).setCellValue("01:2023/BTC");
            dataRow.createCell(3).setCellValue("Test Document");
            dataRow.createCell(4).setCellValue("BTC");
            dataRow.createCell(5).setCellValue("15/01/2023");
            dataRow.createCell(6).setCellValue("15/06/2023");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            return baos.toByteArray();
        }
    }

    @Test
    @DisplayName("Should return exact invalid message when StandardType is not in sheet DM Loại tài liệu")
    void testParseImportFileInvalidStandardTypeMessage() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Data");
            Row headerRow = sheet.createRow(0);
            headerRow.createCell(0).setCellValue("Mã văn bản");
            headerRow.createCell(1).setCellValue("Loại tài liệu*");
            headerRow.createCell(2).setCellValue("Ký hiệu*");
            headerRow.createCell(3).setCellValue("Tên văn bản*");
            headerRow.createCell(4).setCellValue("Cơ quan ban hành*");
            headerRow.createCell(5).setCellValue("Ngày ban hành (dd/MM/yyyy)");
            headerRow.createCell(6).setCellValue("Ngày có hiệu lực (dd/MM/yyyy)");

            Row dataRow = sheet.createRow(1);
            dataRow.createCell(0).setCellValue("RT_TEST_001");
            dataRow.createCell(1).setCellValue("INVALID_STD");
            dataRow.createCell(2).setCellValue("01:2023/BTC");
            dataRow.createCell(3).setCellValue("Test Document");
            dataRow.createCell(4).setCellValue("BTC");
            dataRow.createCell(5).setCellValue("15/01/2023");
            dataRow.createCell(6).setCellValue("15/06/2023");

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            workbook.write(baos);
            byte[] bytes = baos.toByteArray();

            Map<String, Object> parseResult = excelUtil.parseImportFile(
                    new ByteArrayInputStream(bytes),
                    new HashMap<>()
            );

            assertNotNull(parseResult);
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> errors = (List<Map<String, Object>>) parseResult.get("errors");
            assertNotNull(errors);
            assertEquals(1, errors.size());
            assertEquals(2, errors.get(0).get("row"));
            String msg = (String) errors.get(0).get("message");
            assertTrue(msg.contains("regulationType.validation.standardType.invalid") || msg.contains("INVALID_STD"));
        }
    }
}
