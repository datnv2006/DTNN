package com.fis.inventory.service.impl;

import com.fis.core.exception.BadRequestException;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.service.MinistryCatalogService;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Nhập từ file: cùng bộ luật và cách diễn đạt lỗi với form, một dòng nhiều lỗi nối bằng "; ", dòng lỗi không chặn cả file. */
class MinistryFileProcessorTest {

    private static final DateTimeFormatter DMY = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private MinistryFileProcessor processor;
    private MinistryExcelHelper excel;

    @BeforeEach
    void setUp() {
        MinistryCatalogService catalog = mock(MinistryCatalogService.class);
        when(catalog.getMinistries()).thenReturn(List.of(MinistryOptionDto.builder().code("BQP").name("Bộ Quốc phòng").build()));
        when(catalog.getMethods("IMPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("NHAP_MUA").build()));
        when(catalog.getMethods("EXPORT")).thenReturn(List.of(MinistryOptionDto.builder().code("XUAT_BAN").build()));
        when(catalog.getCategories("BQP")).thenReturn(List.of(MinistryOptionDto.builder().id(1L).code("LT").build()));
        when(catalog.getGoods(1L)).thenReturn(List.of(MinistryOptionDto.builder().id(10L).code("G1").build()));
        when(catalog.getWarehouses("BQP")).thenReturn(List.of(QualityOptionDto.builder().value(100L).code("K1").build()));
        when(catalog.getParams()).thenReturn(Map.of("validDays", 7, "lockDays", 7));
        var messages = TestMessages.vi();
        MinistryRecordValidator validator = new MinistryRecordValidator(catalog, messages);
        excel = new MinistryExcelHelper(catalog, null, null, null, messages);
        processor = new MinistryFileProcessor(validator, excel, messages);
    }

    private MockMultipartFile workbook(MinistryDirection direction, List<String[]> rows) throws IOException {
        try (Workbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = book.createSheet("Mau");
            Row header = sheet.createRow(0);
            List<String> headers = excel.templateHeaders(direction);
            for (int c = 0; c < headers.size(); c++) {
                header.createCell(c).setCellValue(headers.get(c));
            }
            int r = 1;
            for (String[] values : rows) {
                Row row = sheet.createRow(r++);
                for (int c = 0; c < values.length; c++) {
                    row.createCell(c).setCellValue(values[c]);
                }
            }
            book.write(out);
            return new MockMultipartFile("file", "x.xlsx", "application/octet-stream", out.toByteArray());
        }
    }

    private static List<String[]> rows(String[]... values) {
        return java.util.Arrays.asList(values);
    }

    private static String today() {
        return MinistryDates.today().format(DMY);
    }

    private static String[] row(String date, String category, String qty) {
        return new String[]{"BQP", date, "NHAP_MUA", category, "G1", qty, "1.000", "K1", ""};
    }

    @Test
    void validRowsAreWrittenAndInvalidRowsDoNotBlockTheFile() throws IOException {
        List<MinistryRecord> written = new ArrayList<>();
        String tomorrow = MinistryDates.today().plusDays(1).format(DMY);
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, List.of(
                row(today(), "LT", "10"),
                row(tomorrow, "XX", "0"),
                row(today(), "LT", "5")));

        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.IMPORT, written::add);

        assertEquals(3, outcome.total());
        assertEquals(2, outcome.success());
        assertEquals(1, outcome.failed());
        assertEquals(2, written.size());
        assertEquals(1L, written.get(0).goodsCategoryId());
        assertEquals(10L, written.get(0).goodsId());
        assertEquals(0, new java.math.BigDecimal("1000").compareTo(written.get(0).unitPrice()));
    }

    @Test
    void severalErrorsOnOneRowUseTheFormWordingJoinedBySemicolon() throws IOException {
        String tomorrow = MinistryDates.today().plusDays(1).format(DMY);
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, rows(row(tomorrow, "XX", "0")));

        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.IMPORT, r -> { });

        assertEquals(1, outcome.failed());
        String message = errorColumnOf(outcome, 1);
        assertEquals("Ngày nhập không được lớn hơn ngày hiện tại (" + today() + ").; Số lượng phải lớn hơn 0.; "
                + "Danh mục hàng DTQG không thuộc Bộ/Ngành đã chọn.", message);
    }

    @Test
    void unparsableDateIsReportedOnceWithoutAlsoSayingItIsMissing() throws IOException {
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, rows(row("31/02/2026", "LT", "10")));

        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.IMPORT, r -> { });

        assertEquals("Ngày nhập không đúng định dạng dd/MM/yyyy.", errorColumnOf(outcome, 1));
    }

    @Test
    void exportRowsUseExportWordingAndExportsStockErrorsComeFromTheWriter() throws IOException {
        String[] bad = {"BQP", today(), "XUAT_BAN", "LT", "G1", "5", "100", "K1", ""};
        MockMultipartFile file = workbook(MinistryDirection.EXPORT, rows(bad));

        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.EXPORT, r -> {
            throw new jakarta.validation.ValidationException("Số lượng xuất (5) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (0).");
        });

        assertEquals(1, outcome.failed());
        assertEquals("Số lượng xuất (5) vượt quá tồn kho thực hiện hiện có tại kho đã chọn (0).", errorColumnOf(outcome, 1));
    }

    @Test
    void allRowsValidMeansNoErrorFile() throws IOException {
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, rows(row(today(), "LT", "10")));
        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.IMPORT, r -> { });
        assertNull(outcome.errorFileBase64());
        assertEquals(1, outcome.success());
    }

    @Test
    void fileWithOtherHeadersIsRejectedAsNotTheTemplate() throws IOException {
        MockMultipartFile imp = workbook(MinistryDirection.IMPORT, rows(row(today(), "LT", "10")));
        BadRequestException e = assertThrows(BadRequestException.class,
                () -> processor.process(imp, MinistryDirection.EXPORT, r -> { }));
        assertEquals("File không đúng mẫu. Vui lòng tải file mẫu và nhập lại.", e.getMessage());
    }

    @Test
    void templateHeadersFollowTheMdExactly() {
        assertEquals(List.of("Bộ/Ngành (*)", "Ngày nhập (*)", "Loại nhập (*)", "Mã Danh mục hàng (*)", "Mã hàng (*)",
                "Số lượng (*)", "Đơn giá (đồng) (*)", "Mã Kho dự trữ (*)", "Ghi chú"),
                excel.templateHeaders(MinistryDirection.IMPORT));
        assertEquals(List.of("Bộ/Ngành (*)", "Ngày xuất (*)", "Loại xuất (*)", "Mã Danh mục hàng (*)", "Mã hàng (*)",
                "Số lượng (*)", "Đơn giá (đồng) (*)", "Mã Kho dự trữ (*)", "Ghi chú"),
                excel.templateHeaders(MinistryDirection.EXPORT));
    }

    /** Ô "Ghi chú lỗi" (cột sau 9 cột mẫu) của dòng {@code rowIndex} trong file kết quả. */
    private static String errorColumnOf(MinistryFileProcessor.Outcome outcome, int rowIndex) throws IOException {
        byte[] bytes = Base64.getDecoder().decode(outcome.errorFileBase64());
        try (Workbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = book.getSheetAt(0);
            assertEquals("Ghi chú lỗi", sheet.getRow(0).getCell(MinistryExcelHelper.TEMPLATE_COLUMNS).getStringCellValue());
            return sheet.getRow(rowIndex).getCell(MinistryExcelHelper.TEMPLATE_COLUMNS).getStringCellValue();
        }
    }

    @Test
    void unexpectedExceptionOnOneRowIsThatRowsErrorAndTheResultIsStillReturned() throws IOException {
        List<MinistryRecord> written = new ArrayList<>();
        int[] calls = {0};
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, rows(
                row(today(), "LT", "10"), row(today(), "LT", "20"), row(today(), "LT", "30")));

        MinistryFileProcessor.Outcome outcome = processor.process(file, MinistryDirection.IMPORT, r -> {
            if (++calls[0] == 2) {
                throw new IllegalStateException("db down");
            }
            written.add(r);
        });

        assertEquals(3, outcome.total());
        assertEquals(2, outcome.success());
        assertEquals(1, outcome.failed());
        assertEquals(2, written.size());
        assertEquals("Không ghi được dòng này.", errorColumnOf(outcome, 2));
    }

    @Test
    void fileWithMoreThan2000DataRowsIsRejectedBeforeAnyRowIsProcessed() throws IOException {
        List<String[]> many = new ArrayList<>();
        for (int i = 0; i < 2001; i++) {
            many.add(row(today(), "LT", "1"));
        }
        MockMultipartFile file = workbook(MinistryDirection.IMPORT, many);
        int[] writes = {0};

        BadRequestException e = assertThrows(BadRequestException.class,
                () -> processor.process(file, MinistryDirection.IMPORT, r -> writes[0]++));

        assertEquals("File vượt quá 2000 dòng dữ liệu.", e.getMessage());
        assertEquals(0, writes[0]);
    }

    @Test
    void fileWithExactly2000DataRowsIsAccepted() throws IOException {
        List<String[]> rows = new ArrayList<>();
        for (int i = 0; i < 2000; i++) {
            rows.add(row(today(), "LT", "1"));
        }
        int[] writes = {0};
        MinistryFileProcessor.Outcome outcome = processor.process(workbook(MinistryDirection.IMPORT, rows),
                MinistryDirection.IMPORT, r -> writes[0]++);
        assertEquals(2000, outcome.success());
        assertEquals(2000, writes[0]);
    }

    @Test
    void notAnXlsxPackageIsRejectedAsUnreadable() {
        MockMultipartFile junk = new MockMultipartFile("file", "x.xlsx", "application/octet-stream", "not a zip".getBytes());
        BadRequestException e = assertThrows(BadRequestException.class,
                () -> processor.process(junk, MinistryDirection.IMPORT, r -> { }));
        assertEquals("Không đọc được file. Vui lòng dùng file Excel (.xlsx) theo mẫu.", e.getMessage());
    }
}
