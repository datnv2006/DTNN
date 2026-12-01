package com.fis.inventory.service.impl;

import com.fis.inventory.service.impl.DocRegisterExcelHelper.CsvRecord;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.HeaderException;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportColumn;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportException;
import com.fis.inventory.service.impl.DocRegisterExcelHelper.ImportRow;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Định dạng file của màn Quản lý chứng thư: cột xuất, đọc file nhập theo nhãn cột (+ chặn file sai định dạng/quá lớn), ghép khoảng ngày, tách CSV dùng chung. */
class DocRegisterExcelHelperTest {

    /** Dấu thứ tự byte UTF-8 đầu file CSV — viết bằng mã số để công cụ soạn thảo không làm mất ký tự vô hình. */
    private static final String BOM = String.valueOf((char) 0xFEFF);

    private final DocRegisterExcelHelper helper = new DocRegisterExcelHelper();

    @Test
    @DisplayName("Chỉ nhận .xlsx / .xls (md: 'Chỉ nhận .xlsx, .xls'), không phân biệt hoa thường")
    void isSupported() {
        assertThat(DocRegisterExcelHelper.isSupported("a.xlsx")).isTrue();
        assertThat(DocRegisterExcelHelper.isSupported("a.XLS")).isTrue();
        assertThat(DocRegisterExcelHelper.isSupported("danh sach.CSV")).isFalse();
        assertThat(DocRegisterExcelHelper.isSupported("a.pdf")).isFalse();
        assertThat(DocRegisterExcelHelper.isSupported("xlsx")).isFalse();
        assertThat(DocRegisterExcelHelper.isSupported(null)).isFalse();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // CSV
    // ---------------------------------------------------------------------------------------------------------------

    @Test
    @DisplayName("CSV: bỏ BOM, tự dò dấu ';', ô trong nháy kép chứa dấu phân cách / nháy kép / xuống dòng; số dòng vật lý đúng")
    void parseCsv_semicolonQuotesAndBom() {
        String text = BOM + "a;b;c\r\n1;\"x;y\";\"nói \"\"xin chào\"\"\"\r\n2;\"dòng 1\ndòng 2\";z\r\n3;4;5\r\n";

        List<CsvRecord> records = DocRegisterExcelHelper.parseCsv(text);

        assertThat(records).hasSize(4);
        assertThat(records.get(0).cells()).containsExactly("a", "b", "c");
        assertThat(records.get(1).cells()).containsExactly("1", "x;y", "nói \"xin chào\"");
        assertThat(records.get(2).cells()).containsExactly("2", "dòng 1\ndòng 2", "z");
        // ô có xuống dòng chiếm 2 dòng vật lý ⇒ dòng sau nó là dòng 5, không phải 4
        assertThat(records).extracting(CsvRecord::line).containsExactly(1, 2, 3, 5);
    }

    @Test
    @DisplayName("CSV: dấu phẩy là mặc định, dòng cuối không có xuống dòng vẫn đọc được")
    void parseCsv_commaAndNoTrailingNewline() {
        List<CsvRecord> records = DocRegisterExcelHelper.parseCsv("a,b\n1,2");

        assertThat(records).extracting(CsvRecord::cells).containsExactly(List.of("a", "b"), List.of("1", "2"));
    }

    @Test
    @DisplayName("CSV rỗng/null không lỗi")
    void parseCsv_empty() {
        assertThat(DocRegisterExcelHelper.parseCsv("")).isEmpty();
        assertThat(DocRegisterExcelHelper.parseCsv(null)).isEmpty();
    }

    @Test
    @DisplayName("CSV: dòng trống KHÔNG được cấp phát (file toàn xuống dòng không phình bộ nhớ) nhưng số dòng thật vẫn đếm đúng")
    void parseCsv_blankLinesAreNotKept() {
        String text = "a;b\n" + "\n".repeat(200_000) + "1;2\n";

        List<CsvRecord> records = DocRegisterExcelHelper.parseCsv(text);

        assertThat(records).hasSize(2);
        assertThat(records.get(1).line()).isEqualTo(200_002);
    }

    @Test
    @DisplayName("CSV: quá 5000 dòng dữ liệu dừng NGAY khi đang đọc, ô quá dài bị từ chối")
    void parseCsv_limits() {
        StringBuilder many = new StringBuilder("a;b\n");
        for (int i = 0; i < 5001; i++) {
            many.append(i).append(";x\n");
        }
        assertThatThrownBy(() -> DocRegisterExcelHelper.parseCsv(many.toString()))
                .isInstanceOfSatisfying(ImportException.class, e -> {
                    assertThat(e.getMessageKey()).isEqualTo("docRegister.import.file.tooManyRows");
                    assertThat(e.getArgs()).containsExactly(5000);
                });

        // đúng 5000 dòng dữ liệu (+ tiêu đề) thì qua
        StringBuilder ok = new StringBuilder("a;b\n");
        for (int i = 0; i < 5000; i++) {
            ok.append(i).append(";x\n");
        }
        assertThat(DocRegisterExcelHelper.parseCsv(ok.toString())).hasSize(5001);

        assertThatThrownBy(() -> DocRegisterExcelHelper.parseCsv("a;b\n1;" + "x".repeat(5001) + "\n"))
                .isInstanceOfSatisfying(ImportException.class, e -> {
                    assertThat(e.getMessageKey()).isEqualTo("docRegister.import.file.cellTooLong");
                    assertThat(e.getArgs()).containsExactly(2);
                });
    }

    @Test
    @DisplayName("CSV giải mã: UTF-8 hợp lệ giữ nguyên; CSV ANSI tiếng Việt (Windows-1258, Excel 'CSV (Comma delimited)') không vỡ chữ")
    void decodeCsv_utf8ThenWindows1258() {
        assertThat(DocRegisterExcelHelper.decodeCsv("Chứng thư giám định".getBytes(StandardCharsets.UTF_8)))
                .isEqualTo("Chứng thư giám định");

        Assumptions.assumeTrue(Charset.isSupported("windows-1258"), "JDK không có bảng mã windows-1258");
        // cp1258 chỉ có sẵn chữ Đ ô ư ơ â ê ă; dấu thanh là ký tự ghép riêng, nên dùng chuỗi không dấu thanh để mã hóa tròn vòng.
        byte[] ansi = "Đô Lương".getBytes(Charset.forName("windows-1258"));
        assertThat(new String(ansi, StandardCharsets.UTF_8)).isNotEqualTo("Đô Lương");   // byte này KHÔNG phải UTF-8 hợp lệ
        String decoded = DocRegisterExcelHelper.decodeCsv(ansi);
        assertThat(Normalizer.normalize(decoded, Normalizer.Form.NFC)).isEqualTo("Đô Lương");
    }

    @Test
    @DisplayName("Tiêu đề theo NHÃN: có hoặc không có ' (*)', đảo thứ tự cột, viết thường, gạch '-' thay '—' đều đọc đúng cột")
    void read_columnsByLabelInAnyOrder() throws Exception {
        byte[] bytes = xlsx(List.of("Ngày cấp", "số chứng thư / số phiếu (*)", "Tổ chức giám định", "Loại hàng (*)",
                        "Tên hàng hóa", "Số hợp đồng", "Loại chứng từ (*)", "File tài liệu đính kèm (*)",
                        "Thời gian giám định - Ngày nhận"),
                List.of("10/06/2026", "N-1", "Vinacontrol", "Lương thực", "Gạo tẻ", "HD-1", "Chứng thư giám định", "",
                        "03/06/2026"));

        List<ImportRow> rows = helper.read(xlsxFile(bytes));

        assertThat(rows).singleElement().satisfies(row -> {
            assertThat(row.line()).isEqualTo(2);
            assertThat(row.cell(ImportColumn.CONTRACT_NO)).isEqualTo("HD-1");
            assertThat(row.cell(ImportColumn.DOC_NO)).isEqualTo("N-1");
            assertThat(row.cell(ImportColumn.DOC_DATE)).isEqualTo("10/06/2026");
            assertThat(row.cell(ImportColumn.PHYS_SAMPLE_DATE)).isEqualTo("03/06/2026");
            assertThat(row.cell(ImportColumn.NOTE)).isEmpty();   // file không có cột Ghi chú
        });
    }

    @Test
    @DisplayName("Thiếu cột bắt buộc / có cột lạ → 'File chưa đúng định dạng' kèm 2 danh sách (bắt buộc = cột có mặt, không kiểm ô)")
    void read_missingAndInvalidColumnsRejected() throws Exception {
        byte[] bytes = xlsx(List.of("Số hợp đồng (*)", "Loại chứng từ", "Số chứng thư / Số phiếu", "Ngày cấp", "Cột lạ",
                        "Tên hàng hóa", "Tổ chức giám định"),
                List.of("HD-1", "", "N-1", "", "x", "", ""));

        assertThatThrownBy(() -> helper.read(xlsxFile(bytes))).isInstanceOfSatisfying(HeaderException.class, e -> {
            assertThat(e.getMessageKey()).isEqualTo("docRegister.import.file.wrongFormat");
            assertThat(e.getMissing()).containsExactly("Loại hàng (*)", "File tài liệu đính kèm (*)");
            assertThat(e.getInvalid()).containsExactly("Cột lạ");
        });
        // File có cột lạ kiểu danh sách lưới (cột STT, ...) cũng bị từ chối
        byte[] exported = xlsx(List.of("STT", "Số hợp đồng", "Loại chứng từ", "Số chứng thư / Số phiếu"), List.of("1", "HD-1"));
        assertThatThrownBy(() -> helper.read(xlsxFile(exported))).isInstanceOfSatisfying(HeaderException.class,
                e -> assertThat(e.getInvalid()).contains("STT"));
        // Dữ liệu nằm dưới cột không có tiêu đề cũng là cột không hợp lệ
        List<String> withBlank = new java.util.ArrayList<>(templateHeaders());
        withBlank.add("");
        List<String> data = new java.util.ArrayList<>(java.util.Collections.nCopies(withBlank.size(), ""));
        data.set(3, "N-1");
        data.set(withBlank.size() - 1, "lạc chỗ");
        String lastColumn = org.apache.poi.ss.util.CellReference.convertNumToColString(withBlank.size() - 1);
        assertThatThrownBy(() -> helper.read(xlsxFile(xlsx(withBlank, data))))
                .isInstanceOfSatisfying(HeaderException.class, e -> assertThat(e.getInvalid()).containsExactly("Cột " + lastColumn));
    }

    @Test
    @DisplayName("Không có dòng dữ liệu → danh sách rỗng ('File không có dữ liệu') TRƯỚC khi xét tiêu đề, kể cả tiêu đề sai")
    void read_noDataRowsBeforeHeaderCheck() throws Exception {
        assertThat(helper.read(xlsxFile(xlsx(List.of("A", "B"))))).isEmpty();
        assertThat(helper.read(xlsxFile(xlsx(templateHeaders())))).isEmpty();
    }

    @Test
    @DisplayName("Đọc file .xlsx: ô ngày → dd/MM/yyyy, ô số không còn '.0', dòng trống bị bỏ qua, số dòng thật trong file")
    void read_xlsx() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            Row data = sheet.createRow(1);
            data.createCell(ImportColumn.CONTRACT_NO.ordinal()).setCellValue(12345);
            data.createCell(ImportColumn.DOC_TYPE.ordinal()).setCellValue("Chứng thư giám định");
            var dateCell = data.createCell(ImportColumn.DOC_DATE.ordinal());
            dateCell.setCellValue(java.sql.Date.valueOf(LocalDate.of(2026, 6, 10)));
            var style = workbook.createCellStyle();
            style.setDataFormat(workbook.getCreationHelper().createDataFormat().getFormat("dd/mm/yyyy"));
            dateCell.setCellStyle(style);
            data.createCell(ImportColumn.QUANTITY.ordinal()).setCellValue(12.5);
            sheet.createRow(2); // dòng trống hoàn toàn
            Row last = sheet.createRow(3);
            last.createCell(ImportColumn.CONTRACT_NO.ordinal()).setCellValue("HD-9");
            workbook.write(out);
            bytes = out.toByteArray();
        }

        List<ImportRow> rows = helper.read(xlsxFile(bytes));

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).line()).isEqualTo(2);
        assertThat(rows.get(0).cell(ImportColumn.CONTRACT_NO)).isEqualTo("12345");
        assertThat(rows.get(0).cell(ImportColumn.DOC_TYPE)).isEqualTo("Chứng thư giám định");
        assertThat(rows.get(0).cell(ImportColumn.DOC_DATE)).isEqualTo("10/06/2026");
        assertThat(rows.get(0).cell(ImportColumn.QUANTITY)).isEqualTo("12.5");
        assertThat(rows.get(1).line()).isEqualTo(4);
        assertThat(rows.get(1).cell(ImportColumn.CONTRACT_NO)).isEqualTo("HD-9");
    }

    @Test
    @DisplayName("Đọc file .xlsx: ô SỐ ở cột Số lượng dạng ddd.ddd (vd 12,345 tấn) không bị coi là mơ hồ; các cột khác giữ nguyên")
    void read_xlsxNumericQuantityWithThreeDecimals() throws Exception {
        int quantity = ImportColumn.QUANTITY.ordinal();
        byte[] bytes;
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            Row first = sheet.createRow(1);
            first.createCell(0).setCellValue(1.234);      // cột chữ (số hợp đồng) dạng số: KHÔNG được thêm số 0
            first.createCell(quantity).setCellValue(12.345);
            Row second = sheet.createRow(2);
            second.createCell(0).setCellValue("HD-2");
            second.createCell(quantity).setCellValue(1234.567);  // 4 chữ số nguyên: không mơ hồ, giữ nguyên
            Row third = sheet.createRow(3);
            third.createCell(0).setCellValue("HD-3");
            third.createCell(quantity).setCellValue(1234);       // số nguyên
            workbook.write(out);
            bytes = out.toByteArray();
        }

        List<ImportRow> rows = helper.read(xlsxFile(bytes));

        assertThat(rows).hasSize(3);
        assertThat(rows.get(0).cell(ImportColumn.CONTRACT_NO)).isEqualTo("1.234");
        assertThat(rows.get(0).cell(ImportColumn.QUANTITY)).isEqualTo("12.3450");
        assertThat(rows.get(1).cell(ImportColumn.QUANTITY)).isEqualTo("1234.567");
        assertThat(rows.get(2).cell(ImportColumn.QUANTITY)).isEqualTo("1234");
    }

    @Test
    @DisplayName("File tham chiếu BA Import-chung-thu-CTGD-Gao-2026.xlsx (28 cột, 458 dòng) đọc đủ, đúng cột")
    void read_baReferenceFile() throws Exception {
        byte[] bytes;
        try (var in = getClass().getResourceAsStream("/doc-register/Import-chung-thu-CTGD-Gao-2026.xlsx")) {
            assertThat(in).isNotNull();
            bytes = in.readAllBytes();
        }

        List<ImportRow> rows = helper.read(xlsxFile(bytes));

        assertThat(rows).hasSize(458);
        ImportRow first = rows.get(0);
        assertThat(first.cell(ImportColumn.CONTRACT_NO)).isEqualTo("HD2600116781_2605221226");
        assertThat(first.cell(ImportColumn.DOC_NO)).isEqualTo("26G01GND00460-02");
        assertThat(first.cell(ImportColumn.DOC_DATE)).isEqualTo("2026-06-04");
        assertThat(first.cell(ImportColumn.WAREHOUSE)).isEqualTo("ĐK8.KV1 - Kho Phúc Yên");
        assertThat(first.cell(ImportColumn.QUANTITY)).isEqualTo("1500");
        assertThat(first.cell(ImportColumn.PHYS_SAMPLE_DATE)).isEqualTo("2026-05-26");
        assertThat(first.cell(ImportColumn.ATTACHMENTS)).isEmpty();
    }

    @Test
    @DisplayName("numericText: chỉ cột Số lượng và chỉ dạng ddd.ddd mới thêm số 0 cuối; giá trị số không đổi")
    void numericText_onlyQuantityColumnAndOnlyAmbiguousShape() {
        assertThat(DocRegisterExcelHelper.numericText(1.234, true)).isEqualTo("1.2340");
        assertThat(DocRegisterExcelHelper.numericText(123.456, true)).isEqualTo("123.4560");
        assertThat(DocRegisterExcelHelper.numericText(1.234, false)).isEqualTo("1.234");
        assertThat(DocRegisterExcelHelper.numericText(12.5, true)).isEqualTo("12.5");
        assertThat(DocRegisterExcelHelper.numericText(1234.567, true)).isEqualTo("1234.567");
        assertThat(DocRegisterExcelHelper.numericText(1234, true)).isEqualTo("1234");
        assertThat(DocRegisterExcelHelper.numericText(-1.234, true)).isEqualTo("-1.234");
    }

    @Test
    @DisplayName("Đọc file .xls (định dạng Excel cũ, HSSF) — md dòng 62 yêu cầu nhận .xls")
    void read_xls() throws Exception {
        byte[] bytes;
        try (Workbook workbook = new HSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            Row data = sheet.createRow(1);
            data.createCell(ImportColumn.CONTRACT_NO.ordinal()).setCellValue("HD-1");
            data.createCell(ImportColumn.DOC_TYPE.ordinal()).setCellValue("Phiếu an toàn thực phẩm");
            data.createCell(ImportColumn.DOC_NO.ordinal()).setCellValue("26G15TND13472-01");
            data.createCell(ImportColumn.DOC_DATE.ordinal()).setCellValue("10/06/2026");
            workbook.write(out);
            bytes = out.toByteArray();
        }

        List<ImportRow> rows = helper.read(new MockMultipartFile("file", "cu.xls", "application/vnd.ms-excel", bytes));

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).cell(ImportColumn.CONTRACT_NO)).isEqualTo("HD-1");
        assertThat(rows.get(0).cell(ImportColumn.DOC_NO)).isEqualTo("26G15TND13472-01");
        assertThat(rows.get(0).cell(ImportColumn.DOC_DATE)).isEqualTo("10/06/2026");
    }

    @Test
    @DisplayName("Excel: sheet có dòng thứ 50.001 trở đi bị từ chối; quá 5000 dòng có chữ bị từ chối; ô quá dài bị từ chối")
    void read_xlsxLimits() throws Exception {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            sheet.createRow(50_001).createCell(0).setCellValue("xa");
            assertImportError(workbook, "docRegister.import.file.tooManyRows");
        }
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            for (int r = 1; r <= 5001; r++) {
                sheet.createRow(r).createCell(0).setCellValue("HD-" + r);
            }
            assertImportError(workbook, "docRegister.import.file.tooManyRows");
        }
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            writeTemplateHeader(sheet);
            sheet.createRow(1).createCell(2).setCellValue("x".repeat(5001));
            assertImportError(workbook, "docRegister.import.file.cellTooLong");
        }
    }

    @Test
    @DisplayName("File hỏng → IllegalStateException để service báo 'không đọc được file'")
    void read_corruptFile() {
        MockMultipartFile file = new MockMultipartFile("file", "hong.xlsx", "application/octet-stream",
                "không phải excel".getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> helper.read(file)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("File mẫu nhập: 1 dòng tiêu đề = nhãn các cột nhập được, bắt buộc có ' (*)' — đúng 28 tiêu đề file tham chiếu BA; cột văn bản định dạng Text, cột Số lượng thì không")
    void template_hasImportHeadersAndTextColumns() throws Exception {
        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(helper.buildTemplate()))) {
            Sheet sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(0);
            List<String> headers = new java.util.ArrayList<>();
            header.forEach(cell -> headers.add(cell.getStringCellValue()));
            assertThat(headers).containsExactly("Số hợp đồng (*)", "Ngày ký hợp đồng", "Loại chứng từ (*)",
                    "Số chứng thư / Số phiếu (*)", "Ngày cấp (*)", "Chi cục DTNN khu vực", "Điểm kho", "Loại hàng (*)",
                    "Tên hàng hóa (*)", "Số lượng hàng giám định (tấn)", "Nhà cung cấp", "Tổ chức giám định (*)",
                    "Tổ chức thử nghiệm", "Địa điểm lấy mẫu/giám định", "Thời gian giám định — Ngày nhận",
                    "Thời gian giám định — Ngày trả", "Chỉ tiêu ATTP — Ngày nhận", "Chỉ tiêu ATTP — Ngày trả",
                    "Thời gian giám định", "Chỉ tiêu ATTP", "Ngày đơn vị báo cáo", "Gói thầu", "Ghi chú", "Mô tả",
                    "File tài liệu đính kèm (*)", "Người tạo", "Ngày tạo", "Trạng thái");
            assertThat(sheet.getLastRowNum()).isZero();

            CellStyle text = sheet.getColumnStyle(ImportColumn.DOC_NO.ordinal());
            assertThat(text).isNotNull();
            assertThat(text.getDataFormatString()).isEqualTo("@");
            assertThat(sheet.getColumnStyle(ImportColumn.DOC_DATE.ordinal()).getDataFormatString()).isEqualTo("@");
            assertThat(sheet.getColumnStyle(ImportColumn.QUANTITY.ordinal()).getDataFormatString()).isNotEqualTo("@");
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Hỗ trợ
    // ---------------------------------------------------------------------------------------------------------------

    private static MockMultipartFile xlsxFile(byte[] bytes) {
        return new MockMultipartFile("file", "nhap.xlsx", "application/octet-stream", bytes);
    }

    /** Workbook 1 sheet: dòng 1 = {@code headers}, các dòng sau = {@code rows} (ô chữ). */
    @SafeVarargs
    private static byte[] xlsx(List<String> headers, List<String>... rows) throws Exception {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Sheet1");
            List<List<String>> all = new java.util.ArrayList<>();
            all.add(headers);
            all.addAll(List.of(rows));
            for (int r = 0; r < all.size(); r++) {
                Row row = sheet.createRow(r);
                for (int c = 0; c < all.get(r).size(); c++) {
                    row.createCell(c).setCellValue(all.get(r).get(c));
                }
            }
            workbook.write(out);
            return out.toByteArray();
        }
    }

    private static List<String> templateHeaders() {
        return java.util.Arrays.stream(ImportColumn.values()).map(ImportColumn::templateLabel).toList();
    }

    private void assertImportError(Workbook workbook, String expectedKey) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        MockMultipartFile file = new MockMultipartFile("file", "nhap.xlsx", "application/octet-stream", out.toByteArray());
        assertThatThrownBy(() -> helper.read(file)).isInstanceOfSatisfying(ImportException.class,
                e -> assertThat(e.getMessageKey()).isEqualTo(expectedKey));
    }

    private static void writeTemplateHeader(Sheet sheet) {
        Row header = sheet.createRow(0);
        List<String> headers = templateHeaders();
        for (int i = 0; i < headers.size(); i++) {
            header.createCell(i).setCellValue(headers.get(i));
        }
    }
}
