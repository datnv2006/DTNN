package com.fis.inventory.service.impl;

import com.fis.inventory.dto.QualityMonthlyMetaDto;
import com.fis.inventory.dto.QualityMonthlyResultDto;
import com.fis.inventory.model.QualityMonthlyTemplate;
import com.fis.inventory.model.QualityMonthlyTemplate.ColumnType;
import com.fis.inventory.model.QualityMonthlyTemplate.HeaderCell;
import com.fis.inventory.model.QualityMonthlyTemplate.InputColumn;
import com.fis.inventory.model.QualityMonthlyTemplate.TableColumn;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Ghi / đọc file Excel của màn "Import báo cáo chất lượng theo tháng" (md {@code Import_du_lieu_gao.md}): file mẫu 4 sheet,
 * đọc file nhập (chọn sheet, kiểm tra tiêu đề nhiều tầng), file "kết quả nhập" (file gốc + cột Ghi chú lỗi) và Xuất danh
 * sách.
 *
 * <p>Chỉ lo ĐỊNH DẠNG FILE; tra mã → khoá, kiểm tra nghiệp vụ và lưu nằm ở {@code QualityMonthlyResultServiceImpl}.
 * Cột, tiêu đề, độ rộng lấy từ {@link QualityMonthlyTemplate} (đã thay biến Danh mục dùng chung).</p>
 */
@Slf4j
@Component
public class QualityMonthlyExcelHelper {

    public static final String ERROR_COLUMN = "Ghi chú lỗi";

    /** Chặn file quá lớn làm treo giao dịch nhập. */
    static final int MAX_IMPORT_ROWS = 5000;
    /** Số dòng vật lý tối đa của sheet (kể cả dòng trống) — chặn sheet "kéo dài" hàng triệu dòng rỗng. */
    static final int MAX_SHEET_ROWS = 50_000;
    /** md dòng 86: tìm ô "Mã Kho" ở cột A trong 20 dòng đầu. */
    static final int HEADER_SCAN_ROWS = 20;

    static final String SHEET_WAREHOUSES = "DM kho";
    static final String SHEET_CRITERIA = "DM chỉ tiêu chất lượng";
    static final String SHEET_CONCLUSIONS = "DM kết luận";

    private static final Pattern BUILDING_HEADER = Pattern.compile("^mã kho$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final String KL_SUFFIX = " (nhập";
    private static final String FONT_NAME = "Times New Roman";
    private static final String INTEGER_FORMAT = "#,##0.#####";

    /** Giá trị mẫu của dòng ví dụ (dòng ngay dưới tiêu đề của file mẫu) — chỉ để minh họa cách điền. */
    private static final Map<String, Map<String, Object>> EXAMPLES = Map.of(
            "GAO", Map.ofEntries(Map.entry("QTY_N2", 140), Map.entry("N2_CONC", 99.8), Map.entry("MOISTURE", 13.9),
                    Map.entry("YELLOW_GRAIN", 1.12), Map.entry("COLOR_TASTE_CODE", "0"), Map.entry("MOLD_CODE", "0"),
                    Map.entry("LIVE_INSECT", 0), Map.entry("CONCLUSION_CODE", "0")),
            "THOC", Map.ofEntries(Map.entry("QTY_N2_BAG", 90), Map.entry("N2_CONC", 97.1), Map.entry("GRAIN_TEMP", 28.6),
                    Map.entry("MOISTURE", 13.5), Map.entry("YELLOW_GRAIN", 0.36), Map.entry("COLOR_TASTE_CODE", "0"),
                    Map.entry("MOLD_CODE", "0"), Map.entry("LIVE_INSECT", 0), Map.entry("CONCLUSION_CODE", "0")),
            "MUOI", Map.ofEntries(Map.entry("QTY", 648.782), Map.entry("COLOR_CODE", "0"), Map.entry("TASTE_CODE", "0"),
                    Map.entry("APPEARANCE_CODE", "0"), Map.entry("CONCLUSION_CODE", "0")));

    // ------------------------------------------------------------------------------------------------ kiểu dữ liệu

    /** Ô đọc từ file: chữ chuẩn hoá và (với ô ngày Excel) ngày đã đổi. */
    public record RawCell(String text, LocalDate date) {
        static final RawCell EMPTY = new RawCell("", null);

        public boolean blank() {
            return date == null && (text == null || text.isBlank());
        }
    }

    /** Một dòng dữ liệu: chỉ số dòng trong sheet (0-based), số dòng Excel (1-based) và ô theo thứ tự cột của mẫu. */
    public record RawRow(int rowIndex, int line, List<RawCell> cells) {
        public RawCell cell(int index) {
            return index >= 0 && index < cells.size() ? cells.get(index) : RawCell.EMPTY;
        }
    }

    /** Một tiêu đề cột sai so với file mẫu. */
    public record HeaderError(int line, String column, String expected, String actual) {
    }

    /** Kết quả đọc: sheet + vị trí tiêu đề + dòng dữ liệu, hoặc danh sách tiêu đề sai (khi đó không có dòng nào). */
    public record ReadResult(String sheetName, int headerRowIndex, List<RawRow> rows, List<HeaderError> headerErrors) {
    }

    /** File không dùng được vì lý do người dùng sửa được — mang KHOÁ message để service dựng thông báo. */
    public static class ImportException extends RuntimeException {
        private final String messageKey;
        private final transient Object[] args;

        public ImportException(String messageKey, Object... args) {
            super(messageKey);
            this.messageKey = messageKey;
            this.args = args;
        }

        public String getMessageKey() {
            return messageKey;
        }

        public Object[] getArgs() {
            return args;
        }
    }

    /** Một dòng sheet "DM chỉ tiêu chất lượng". */
    public record CriteriaRow(String setCode, String setName, String type, String itemCode, String itemName,
                              String requirement, String uom) {
    }

    // ------------------------------------------------------------------------------------------------ file mẫu

    /**
     * File mẫu: sheet nhập (tiêu đề nhiều tầng + 1 dòng ví dụ dùng mã thật của dòng đầu "DM kho") + "DM kho" + "DM chỉ
     * tiêu chất lượng" (tham chiếu) + "DM kết luận".
     *
     * @param storedGoods Ngăn/lô (id kho) → tên hàng đang bảo quản (cột cuối của "DM kho")
     */
    public byte[] buildTemplate(QualityMonthlyTemplate template, List<QualityMonthlyLocations.LeafRow> warehouses,
                                Map<Long, String> storedGoods, List<CriteriaRow> criteria,
                                List<QualityMonthlyMetaDto.CodeOption> conclusions, String lotLevelName,
                                String compartmentLevelName, LocalDate today) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            writeInputSheet(workbook, styles, template, warehouses.isEmpty() ? null : warehouses.get(0), today);
            writeWarehouseSheet(workbook, styles, template, warehouses, storedGoods, lotLevelName, compartmentLevelName);
            writeCriteriaSheet(workbook, styles, criteria);
            writeConclusionSheet(workbook, styles, template, conclusions);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi sinh file mẫu import báo cáo chất lượng theo tháng: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể sinh file mẫu", e);
        }
    }

    private void writeInputSheet(Workbook workbook, Styles styles, QualityMonthlyTemplate template,
                                 QualityMonthlyLocations.LeafRow first, LocalDate today) {
        Sheet sheet = workbook.createSheet(template.sheetName());
        List<List<String>> header = template.importHeader();
        int columns = template.inputs().size();
        for (int r = 0; r < header.size(); r++) {
            Row row = sheet.createRow(r);
            if (r < template.importHeights().size()) {
                row.setHeightInPoints(template.importHeights().get(r));
            }
            for (int c = 0; c < columns; c++) {
                Cell cell = row.createCell(c);
                String label = c < header.get(r).size() ? header.get(r).get(c) : null;
                cell.setCellValue(label == null ? "" : label);
                cell.setCellStyle(styles.header);
            }
        }
        for (String range : template.importMerges()) {
            sheet.addMergedRegion(CellRangeAddress.valueOf(range));
        }
        for (int c = 0; c < columns && c < template.importWidths().size(); c++) {
            sheet.setColumnWidth(c, widthOf(template.importWidths().get(c)));
        }
        // Dòng ví dụ dùng mã thật của dòng đầu "DM kho" (Thời điểm kiểm tra = ngày tải file).
        Row example = sheet.createRow(header.size());
        // Danh sách chiều cao gồm cả dòng ví dụ ngay dưới các tầng tiêu đề (theo prototype caoNhap).
        if (template.importHeights().size() > header.size()) {
            example.setHeightInPoints(template.importHeights().get(header.size()));
        }
        Map<String, Object> sample = EXAMPLES.getOrDefault(template.code(), Map.of());
        for (int c = 0; c < columns; c++) {
            InputColumn column = template.inputs().get(c);
            Cell cell = example.createCell(c);
            Object value = exampleValue(column, sample, first, today);
            if (value instanceof Number number) {
                cell.setCellValue(number.doubleValue());
                cell.setCellStyle(styles.data(alignOf(template, c), INTEGER_FORMAT));
            } else {
                cell.setCellValue(value == null ? "" : value.toString());
                cell.setCellStyle(styles.data(alignOf(template, c), null));
            }
        }
    }

    private static Object exampleValue(InputColumn column, Map<String, Object> sample,
                                       QualityMonthlyLocations.LeafRow first, LocalDate today) {
        return switch (column.type()) {
            case WAREHOUSE_CODE -> first == null ? "" : first.buildingCode();
            case LOT_CODE -> first == null ? "" : first.binCode();
            case DATE -> QualityMonthlyCalculator.formatDate(today);
            default -> QualityMonthlyTemplate.COL_NOTE.equals(column.code()) ? "Nhập freetext"
                    : sample.get(column.code());
        };
    }

    private void writeWarehouseSheet(Workbook workbook, Styles styles, QualityMonthlyTemplate template,
                                     List<QualityMonthlyLocations.LeafRow> warehouses, Map<Long, String> storedGoods,
                                     String lotLevelName, String compartmentLevelName) {
        Sheet sheet = workbook.createSheet(SHEET_WAREHOUSES);
        String[] titles = {"STT", "Mã chi cục", "Chi cục", "Mã điểm kho", "Điểm kho",
                template.input(QualityMonthlyTemplate.COL_BUILDING).label() + " (nhập cột A sheet " + template.sheetName() + ")",
                "Tên kho", template.input(QualityMonthlyTemplate.COL_LOT).label() + " (nhập cột B sheet "
                + template.sheetName() + ")", "Tên ngăn/lô", "Cấp", "Tên hàng đang bảo quản"};
        writeSimpleHeader(sheet, styles, titles);
        int r = 1;
        for (QualityMonthlyLocations.LeafRow leaf : warehouses) {
            Row row = sheet.createRow(r);
            String[] values = {String.valueOf(r), leaf.branchCode(), leaf.branchName(), leaf.siteCode(), leaf.siteName(),
                    leaf.buildingCode(), leaf.buildingName(), leaf.binCode(), leaf.binName(),
                    leaf.lot() ? lotLevelName : compartmentLevelName, storedGoods.getOrDefault(leaf.warehouseId(), "")};
            for (int c = 0; c < values.length; c++) {
                Cell cell = row.createCell(c);
                cell.setCellValue(values[c] == null ? "" : values[c]);
                cell.setCellStyle(styles.data(c == 0 || c == 9 ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT, null));
            }
            r++;
        }
        int[] widths = {6, 12, 22, 20, 22, 24, 22, 32, 26, 8, 34};
        for (int c = 0; c < widths.length; c++) {
            sheet.setColumnWidth(c, widthOf(widths[c]));
        }
    }

    private void writeCriteriaSheet(Workbook workbook, Styles styles, List<CriteriaRow> criteria) {
        Sheet sheet = workbook.createSheet(SHEET_CRITERIA);
        writeSimpleHeader(sheet, styles, new String[]{"STT", "Mã bộ chỉ tiêu", "Tên bộ chỉ tiêu / Tên hàng hóa",
                "Loại chỉ tiêu", "Mã chỉ tiêu", "Tên chỉ tiêu", "Yêu cầu", "Đơn vị tính"});
        int r = 1;
        for (CriteriaRow item : criteria) {
            Row row = sheet.createRow(r);
            String[] values = {String.valueOf(r), item.setCode(), item.setName(), item.type(), item.itemCode(),
                    item.itemName(), item.requirement(), item.uom()};
            for (int c = 0; c < values.length; c++) {
                Cell cell = row.createCell(c);
                cell.setCellValue(values[c] == null ? "" : values[c]);
                cell.setCellStyle(styles.data(c == 0 ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT, null));
            }
            r++;
        }
        int[] widths = {6, 18, 42, 18, 24, 24, 26, 10};
        for (int c = 0; c < widths.length; c++) {
            sheet.setColumnWidth(c, widthOf(widths[c]));
        }
    }

    private void writeConclusionSheet(Workbook workbook, Styles styles, QualityMonthlyTemplate template,
                                      List<QualityMonthlyMetaDto.CodeOption> conclusions) {
        Sheet sheet = workbook.createSheet(SHEET_CONCLUSIONS);
        writeSimpleHeader(sheet, styles, new String[]{"STT", "Loại danh mục", "Tên loại danh mục", "Mã", "Tên kết luận",
                "Dùng cho cột"});
        int r = 1;
        for (QualityMonthlyMetaDto.CodeOption option : conclusions) {
            Row row = sheet.createRow(r);
            String[] values = {String.valueOf(r), QualityMonthlyCatalog.CONC_OF_IND, "Kết luận chỉ tiêu", option.getCode(),
                    option.getName(), template.conclusionUsedFor()};
            for (int c = 0; c < values.length; c++) {
                Cell cell = row.createCell(c);
                cell.setCellValue(values[c] == null ? "" : values[c]);
                cell.setCellStyle(styles.data(c == 0 || c == 3 ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT, null));
            }
            r++;
        }
        int[] widths = {6, 14, 24, 8, 22, 22};
        for (int c = 0; c < widths.length; c++) {
            sheet.setColumnWidth(c, widthOf(widths[c]));
        }
    }

    private static void writeSimpleHeader(Sheet sheet, Styles styles, String[] titles) {
        Row row = sheet.createRow(0);
        for (int c = 0; c < titles.length; c++) {
            Cell cell = row.createCell(c);
            cell.setCellValue(titles[c]);
            cell.setCellStyle(styles.header);
        }
    }

    private static HorizontalAlignment alignOf(QualityMonthlyTemplate template, int column) {
        String align = column < template.importAligns().size() ? template.importAligns().get(column) : "left";
        return switch (align) {
            case "right" -> HorizontalAlignment.RIGHT;
            case "center" -> HorizontalAlignment.CENTER;
            default -> HorizontalAlignment.LEFT;
        };
    }

    // ------------------------------------------------------------------------------------------------ đọc file nhập

    public static boolean isSupported(String fileName) {
        String ext = extension(fileName);
        return "xlsx".equals(ext) || "xls".equals(ext);
    }

    /**
     * Đọc file nhập (md "Quy tắc đọc và kiểm tra"): ưu tiên sheet trùng tên sheet của mẫu rồi các sheet khác, lấy sheet đầu
     * tiên có ô "Mã Kho" ở cột A trong 20 dòng đầu; kiểm tiêu đề từng tầng; mỗi dòng sau tiêu đề có Mã Kho hoặc Mã ngăn/lô là
     * một Ngăn/lô, dòng trống bỏ qua.
     *
     * @throws ImportException file không mở được / không có sheet đúng mẫu / quá lớn / không có dòng nào
     */
    public ReadResult read(byte[] content, QualityMonthlyTemplate template) {
        try (InputStream in = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(in)) {
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            for (Sheet sheet : orderedSheets(workbook, template)) {
                int header = findHeaderRow(sheet, formatter);
                if (header >= 0) {
                    return readSheet(sheet, header, template, formatter);
                }
            }
            throw new ImportException("qualityMonthly.import.sheetNotFound");
        } catch (ImportException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("Lỗi đọc file import báo cáo chất lượng theo tháng: {}", e.getMessage(), e);
            throw new ImportException("qualityMonthly.import.file.unreadable", String.valueOf(e.getMessage()));
        }
    }

    private static List<Sheet> orderedSheets(Workbook workbook, QualityMonthlyTemplate template) {
        String wanted = QualityMonthlyTemplate.normalize(template.sheetName());
        List<Sheet> first = new ArrayList<>();
        List<Sheet> others = new ArrayList<>();
        for (int i = 0; i < workbook.getNumberOfSheets(); i++) {
            Sheet sheet = workbook.getSheetAt(i);
            (QualityMonthlyTemplate.normalize(sheet.getSheetName()).equals(wanted) ? first : others).add(sheet);
        }
        first.addAll(others);
        return first;
    }

    private static int findHeaderRow(Sheet sheet, DataFormatter formatter) {
        int last = Math.min(sheet.getLastRowNum(), HEADER_SCAN_ROWS - 1);
        for (int r = 0; r <= last; r++) {
            Row row = sheet.getRow(r);
            if (row != null && BUILDING_HEADER.matcher(text(row.getCell(0), formatter)).matches()) {
                return r;
            }
        }
        return -1;
    }

    private ReadResult readSheet(Sheet sheet, int headerRow, QualityMonthlyTemplate template, DataFormatter formatter) {
        if (sheet.getLastRowNum() > MAX_SHEET_ROWS) {
            throw new ImportException("qualityMonthly.import.file.tooManyRows", String.valueOf(MAX_IMPORT_ROWS));
        }
        List<HeaderError> headerErrors = checkHeader(sheet, headerRow, template, formatter);
        if (!headerErrors.isEmpty()) {
            return new ReadResult(sheet.getSheetName(), headerRow, List.of(), headerErrors);
        }
        List<InputColumn> columns = template.inputs();
        List<RawRow> rows = new ArrayList<>();
        for (int r = headerRow + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null || (text(row.getCell(0), formatter).isBlank() && text(row.getCell(1), formatter).isBlank())) {
                continue;
            }
            if (rows.size() >= MAX_IMPORT_ROWS) {
                throw new ImportException("qualityMonthly.import.file.tooManyRows", String.valueOf(MAX_IMPORT_ROWS));
            }
            List<RawCell> cells = new ArrayList<>(columns.size());
            for (int c = 0; c < columns.size(); c++) {
                cells.add(rawCell(row.getCell(c), columns.get(c), formatter));
            }
            rows.add(new RawRow(r, r + 1, cells));
        }
        if (rows.isEmpty()) {
            throw new ImportException("qualityMonthly.import.file.empty");
        }
        return new ReadResult(sheet.getSheetName(), headerRow, rows, List.of());
    }

    /**
     * Kiểm tiêu đề từng tầng theo file mẫu (md dòng 88): so phần nhãn trước " (nhập …", không phân biệt hoa/thường và dấu;
     * ô gộp chỉ so ô trên-trái (nhãn null của mẫu là ô bị gộp thì bỏ qua).
     */
    private static List<HeaderError> checkHeader(Sheet sheet, int headerRow, QualityMonthlyTemplate template,
                                                 DataFormatter formatter) {
        List<HeaderError> errors = new ArrayList<>();
        List<List<String>> expectedTiers = template.importHeader();
        for (int tier = 0; tier < expectedTiers.size(); tier++) {
            Row row = sheet.getRow(headerRow + tier);
            List<String> expectedRow = expectedTiers.get(tier);
            for (int c = 0; c < expectedRow.size(); c++) {
                String expected = expectedRow.get(c);
                if (expected == null) {
                    continue;
                }
                String label = expected.contains(KL_SUFFIX) ? expected.substring(0, expected.indexOf(KL_SUFFIX)) : expected;
                String actual = row == null ? "" : text(row.getCell(c), formatter);
                if (!QualityMonthlyTemplate.normalize(actual).startsWith(QualityMonthlyTemplate.normalize(label))) {
                    errors.add(new HeaderError(headerRow + tier + 1, CellReference.convertNumToColString(c), label, actual));
                }
            }
        }
        return errors;
    }

    /**
     * Một ô thành chữ + ngày. Ô số: ô ngày Excel (hoặc ô số ở cột ngày) → ngày; số thường → chuỗi số dạng thường (không
     * ký hiệu khoa học, dấu chấm thập phân) để service tự đọc "1,999.47", "13,9"…
     */
    private static RawCell rawCell(Cell cell, InputColumn column, DataFormatter formatter) {
        if (cell == null) {
            return RawCell.EMPTY;
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            double value = cell.getNumericCellValue();
            if (column.type() == ColumnType.DATE || DateUtil.isCellDateFormatted(cell)) {
                try {
                    LocalDate date = DateUtil.isCellDateFormatted(cell)
                            ? cell.getLocalDateTimeCellValue().toLocalDate()
                            : QualityMonthlyCalculator.fromExcelSerial(value);
                    return new RawCell(QualityMonthlyCalculator.formatDate(date), date);
                } catch (RuntimeException e) {
                    return new RawCell(formatter.formatCellValue(cell).trim(), null);
                }
            }
            return new RawCell(BigDecimal.valueOf(value).stripTrailingZeros().toPlainString(), null);
        }
        String text = text(cell, formatter);
        return text.isEmpty() ? RawCell.EMPTY : new RawCell(text, null);
    }

    private static String text(Cell cell, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        String raw = type == CellType.STRING ? cell.getStringCellValue() : formatter.formatCellValue(cell);
        return Normalizer.normalize(raw == null ? "" : raw, Normalizer.Form.NFC).replace(' ', ' ').trim();
    }

    // ------------------------------------------------------------------------------------------------ kết quả nhập

    /**
     * Nguyên file gốc + cột "Ghi chú lỗi" ngay sau cột cuối của mẫu (md dòng 71): tiêu đề ở dòng tiêu đề đầu, gộp dọc qua
     * các tầng tiêu đề; mỗi dòng lỗi ghi lý do. File đã có cột này (nhập lại file kết quả) thì ghi đè vào chính ô đó.
     *
     * @param errorsByRowIndex chỉ số dòng trong sheet (0-based) → lỗi của dòng
     */
    public byte[] buildResult(byte[] content, String sheetName, int headerRow, int headerTiers, int columnCount,
                              Map<Integer, String> errorsByRowIndex) {
        try (InputStream in = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(in);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheet(sheetName);
            if (sheet == null) {
                sheet = workbook.getSheetAt(0);
            }
            Styles styles = new Styles(workbook);
            Row header = sheet.getRow(headerRow) == null ? sheet.createRow(headerRow) : sheet.getRow(headerRow);
            Cell title = header.getCell(columnCount) == null ? header.createCell(columnCount) : header.getCell(columnCount);
            title.setCellValue(ERROR_COLUMN);
            title.setCellStyle(styles.header);
            mergeDown(sheet, headerRow, headerTiers, columnCount);
            for (Map.Entry<Integer, String> error : errorsByRowIndex.entrySet()) {
                Row row = sheet.getRow(error.getKey()) == null ? sheet.createRow(error.getKey()) : sheet.getRow(error.getKey());
                Cell cell = row.getCell(columnCount) == null ? row.createCell(columnCount) : row.getCell(columnCount);
                cell.setCellValue(error.getValue());
            }
            sheet.setColumnWidth(columnCount, widthOf(60));
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi dựng file kết quả nhập báo cáo chất lượng theo tháng: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể dựng file kết quả nhập", e);
        }
    }

    private static void mergeDown(Sheet sheet, int headerRow, int tiers, int column) {
        if (tiers < 2) {
            return;
        }
        CellRangeAddress range = new CellRangeAddress(headerRow, headerRow + tiers - 1, column, column);
        for (int i = 0; i < sheet.getNumMergedRegions(); i++) {
            if (sheet.getMergedRegion(i).intersects(range)) {
                return;
            }
        }
        sheet.addMergedRegion(range);
    }

    /** {@code Ket-qua-nhap-<tên file gốc>.xlsx} — đuôi giữ đúng định dạng file gốc (.xls ghi lại bằng HSSF). */
    public static String resultFileName(String originalName, byte[] content) {
        String base = originalName == null ? "" : originalName.replace('\\', '/');
        base = base.substring(base.lastIndexOf('/') + 1);
        int dot = base.lastIndexOf('.');
        base = (dot > 0 ? base.substring(0, dot) : base).replaceAll("[\"\\r\\n]", "-").trim();
        if (base.isEmpty()) {
            base = "file";
        }
        boolean legacy;
        try (InputStream in = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(in)) {
            legacy = workbook instanceof HSSFWorkbook;
        } catch (IOException | RuntimeException e) {
            legacy = false;
        }
        return "Ket-qua-nhap-" + base + (legacy ? ".xls" : ".xlsx");
    }

    // ------------------------------------------------------------------------------------------------ xuất danh sách

    /**
     * Xuất đúng bảng trên màn: cột TT + cột lá của mẫu, tiêu đề nhiều tầng gộp ô, viền / in đậm, Ngăn/lô kèm mã trong ngoặc
     * (md dòng 19).
     */
    public byte[] export(QualityMonthlyTemplate template, List<QualityMonthlyResultDto> rows, String sheetName) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Styles styles = new Styles(workbook);
            Sheet sheet = workbook.createSheet(sheetName);
            List<TableColumn> columns = template.tableColumns();
            int tiers = template.tableHeader().size();
            writeTableHeader(sheet, styles, template, tiers);
            Map<String, Integer> decimalsCache = new HashMap<>();
            int r = tiers;
            int number = 1;
            for (QualityMonthlyResultDto dto : rows) {
                Row row = sheet.createRow(r++);
                Cell stt = row.createCell(0);
                stt.setCellValue(number++);
                stt.setCellStyle(styles.data(HorizontalAlignment.CENTER, null));
                for (int c = 0; c < columns.size(); c++) {
                    writeDataCell(row.createCell(c + 1), styles, columns.get(c), dto.getCells(), decimalsCache);
                }
            }
            for (int c = 0; c < template.exportWidths().size(); c++) {
                sheet.setColumnWidth(c, widthOf(template.exportWidths().get(c)));
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi xuất danh sách import báo cáo chất lượng theo tháng: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel", e);
        }
    }

    /** Tiêu đề nhiều tầng: cột TT chiếm mọi tầng, tiếp theo là các ô của mẫu (ô đã bị ô trên gộp xuống thì bỏ qua). */
    private static void writeTableHeader(Sheet sheet, Styles styles, QualityMonthlyTemplate template, int tiers) {
        int totalColumns = template.tableColumns().size() + 1;
        for (int r = 0; r < tiers; r++) {
            Row row = sheet.createRow(r);
            for (int c = 0; c < totalColumns; c++) {
                Cell cell = row.createCell(c);
                cell.setCellValue("");
                cell.setCellStyle(styles.header);
            }
        }
        sheet.getRow(0).getCell(0).setCellValue("TT");
        addMerge(sheet, 0, tiers - 1, 0, 0);
        Set<String> occupied = new HashSet<>();
        for (int r = 0; r < tiers; r++) {
            occupied.add(r + ":0");
        }
        for (int tier = 0; tier < tiers; tier++) {
            int column = 1;
            for (HeaderCell cell : template.tableHeader().get(tier)) {
                while (occupied.contains(tier + ":" + column)) {
                    column++;
                }
                sheet.getRow(tier).getCell(column).setCellValue(cell.label());
                for (int rr = tier; rr < tier + cell.rowSpan(); rr++) {
                    for (int cc = column; cc < column + cell.colSpan(); cc++) {
                        occupied.add(rr + ":" + cc);
                    }
                }
                addMerge(sheet, tier, tier + cell.rowSpan() - 1, column, column + cell.colSpan() - 1);
                column += cell.colSpan();
            }
        }
    }

    private static void addMerge(Sheet sheet, int firstRow, int lastRow, int firstCol, int lastCol) {
        if (firstRow < lastRow || firstCol < lastCol) {
            sheet.addMergedRegion(new CellRangeAddress(firstRow, lastRow, firstCol, lastCol));
        }
    }

    private static void writeDataCell(Cell cell, Styles styles, TableColumn column, Map<String, Object> cells,
                                      Map<String, Integer> unused) {
        Object value = cells == null ? null : cells.get(column.key());
        HorizontalAlignment align = switch (column.kind()) {
            case NUMBER -> HorizontalAlignment.RIGHT;
            case DATE, CENTER -> HorizontalAlignment.CENTER;
            default -> HorizontalAlignment.LEFT;
        };
        if (value instanceof BigDecimal number) {
            cell.setCellValue(number.doubleValue());
            cell.setCellStyle(styles.data(align, numberFormat(column.decimals())));
            return;
        }
        String text = value == null ? "" : value.toString();
        if (column.kind() == QualityMonthlyTemplate.Kind.DATE && !text.isEmpty()) {
            text = formatIsoDate(text);
        }
        Object secondary = column.secondaryKey() == null || cells == null ? null : cells.get(column.secondaryKey());
        if (secondary != null && !text.isEmpty()) {
            text = text + " (" + secondary + ")";
        }
        cell.setCellValue(text);
        cell.setCellStyle(styles.data(align, null));
    }

    private static String formatIsoDate(String iso) {
        try {
            return QualityMonthlyCalculator.formatDate(LocalDate.parse(iso));
        } catch (java.time.DateTimeException e) {
            return iso;
        }
    }

    /** Định dạng số theo số chữ số thập phân cố định ({@code #,##0.00}); null = bỏ số 0 thừa. */
    static String numberFormat(Integer decimals) {
        if (decimals == null) {
            return INTEGER_FORMAT;
        }
        return decimals <= 0 ? "#,##0" : "#,##0." + "0".repeat(decimals);
    }

    /** {@code Import-bao-cao-chat-luong-<Tên hàng không dấu>-T<MM>-<YYYY>.xlsx} (md dòng 19). */
    public static String exportFileName(String goodsName, int month, int year) {
        String plain = Normalizer.normalize(goodsName == null ? "" : goodsName, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D')
                .replaceAll("[^A-Za-z0-9]+", "-").replaceAll("^-+|-+$", "");
        return String.format(Locale.ROOT, "Import-bao-cao-chat-luong-%s-T%02d-%d.xlsx", plain, month, year);
    }

    /** Tên sheet xuất: "<Mẫu> T<MM>-<YYYY>" (≤ 31 ký tự của Excel). */
    public static String exportSheetName(QualityMonthlyTemplate template, int month, int year) {
        return String.format(Locale.ROOT, "%s T%02d-%d", template.sheetName(), month, year);
    }

    // ------------------------------------------------------------------------------------------------ tiện ích

    private static int widthOf(int chars) {
        return Math.min(chars, 250) * 256 + 256;
    }

    private static String extension(String fileName) {
        if (fileName == null || fileName.lastIndexOf('.') < 0) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    /** Kiểu ô dùng chung của một workbook (Times New Roman 11, viền mảnh, tiêu đề in đậm nền xám). */
    private static final class Styles {
        private final Workbook workbook;
        private final Font regular;
        private final CellStyle header;
        private final Map<String, CellStyle> cache = new LinkedHashMap<>();

        Styles(Workbook workbook) {
            this.workbook = workbook;
            this.regular = workbook.createFont();
            regular.setFontName(FONT_NAME);
            regular.setFontHeightInPoints((short) 11);
            Font bold = workbook.createFont();
            bold.setFontName(FONT_NAME);
            bold.setFontHeightInPoints((short) 11);
            bold.setBold(true);
            this.header = workbook.createCellStyle();
            border(header);
            header.setFont(bold);
            header.setAlignment(HorizontalAlignment.CENTER);
            header.setVerticalAlignment(VerticalAlignment.CENTER);
            header.setWrapText(true);
            header.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }

        CellStyle data(HorizontalAlignment align, String format) {
            return cache.computeIfAbsent(align + "|" + format, key -> {
                CellStyle style = workbook.createCellStyle();
                border(style);
                style.setFont(regular);
                style.setAlignment(align);
                style.setVerticalAlignment(VerticalAlignment.CENTER);
                style.setWrapText(true);
                if (format != null) {
                    style.setDataFormat(workbook.createDataFormat().getFormat(format));
                }
                return style;
            });
        }

        private static void border(CellStyle style) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
        }
    }
}
