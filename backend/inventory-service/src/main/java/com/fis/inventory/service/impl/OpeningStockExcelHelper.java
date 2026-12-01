package com.fis.inventory.service.impl;

import com.fis.inventory.dto.OpeningStockDto;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Ghi/đọc file Excel của màn "Tồn kho ban đầu của Bộ/Ngành": Xuất danh sách, file mẫu nhập, đọc file nhập và dựng file
 * "kết quả nhập" (file gốc + cột "Ghi chú lỗi").
 *
 * <p>Tách khỏi service vì đây là chuyện ĐỊNH DẠNG FILE; tra mã → khóa, kiểm tra nghiệp vụ và lưu nằm ở
 * {@link OpeningStockServiceImpl}. Cột nhập nhận theo NHÃN (có/không có hậu tố " (*)", đảo thứ tự vẫn đọc đúng); cột lạ bỏ
 * qua để file "kết quả nhập" (có thêm cột Ghi chú lỗi) sửa xong nhập lại được.</p>
 */
@Slf4j
@Component
public class OpeningStockExcelHelper {

    /** Cột của sheet {@code Mau} — thứ tự khai báo = thứ tự cột file mẫu (đặc tả: 8 cột). */
    public enum ImportColumn {
        MINISTRY("Bộ/Ngành", true),
        OPENING_DATE("Thời điểm chốt tồn kho", true),
        GOODS_CATEGORY_CODE("Mã Danh mục hàng", true),
        GOODS_CODE("Mã hàng", true),
        QTY("Số tồn kho", true),
        UNIT_PRICE("Đơn giá (đồng)", true),
        WAREHOUSE_CODE("Mã Kho dự trữ", true),
        NOTE("Ghi chú", false);

        private static final Map<String, ImportColumn> BY_KEY = new HashMap<>();

        static {
            for (ImportColumn column : values()) {
                BY_KEY.put(headerKey(column.label), column);
            }
        }

        public final String label;
        public final boolean required;

        ImportColumn(String label, boolean required) {
            this.label = label;
            this.required = required;
        }

        String templateLabel() {
            return required ? label + REQUIRED_SUFFIX : label;
        }
    }

    /** Một dòng dữ liệu: chỉ số dòng trong sheet (0-based, để ghi lại lỗi), số dòng hiển thị (thứ tự dòng dữ liệu, dòng đầu sau tiêu đề = 1) và chữ từng cột. */
    public record ImportRow(int rowIndex, int line, Map<ImportColumn, String> cells) {
        public String cell(ImportColumn column) {
            return cells.getOrDefault(column, "");
        }
    }

    /** File không dùng được vì lý do người dùng sửa được — mang KHÓA message để service dựng thông báo. */
    public static class ImportException extends RuntimeException {
        private final String messageKey;
        private final transient Object[] args;

        ImportException(String messageKey, Object... args) {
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

    public static final String TEMPLATE_FILE_NAME = "bn-ton-kho_mau.xlsx";
    static final String SHEET_TEMPLATE = "Mau";
    static final String SHEET_MINISTRY = "Bo-Nganh";
    static final String SHEET_GOODS_CATEGORY = "Danh-muc-hang-DTQG";
    static final String SHEET_GOODS = "Ten-hang";
    static final String SHEET_WAREHOUSE = "Kho-du-tru";
    static final String ERROR_COLUMN = "Ghi chú lỗi";

    /** Chặn file quá lớn làm treo giao dịch nhập. */
    static final int MAX_IMPORT_ROWS = 5000;
    /** Số dòng vật lý tối đa của sheet (kể cả dòng trống) — chặn sheet "kéo dài" hàng triệu dòng rỗng. */
    static final int MAX_SHEET_ROWS = 50_000;

    private static final String REQUIRED_SUFFIX = " (*)";
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final String NUMBER_FORMAT = "#,##0";

    // ---------------------------------------------------------------------------------------------------------------
    // Xuất danh sách
    // ---------------------------------------------------------------------------------------------------------------

    private static final String[] EXPORT_HEADERS = {
            "STT", "Bộ/Ngành", "Thời điểm chốt tồn kho", "Danh mục hàng DTQG", "Tên hàng", "Đơn vị tính",
            "Số tồn kho", "Đơn giá (đồng)", "Giá trị (đồng)", "Kho dự trữ", "Ngày tạo", "Người tạo",
            "Ngày cập nhật", "Người cập nhật"
    };

    /** Xuất đúng các cột lưới danh sách (trừ Thao tác). */
    public byte[] export(List<OpeningStockDto> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Ton-kho-ban-dau");
            writeHeader(workbook, sheet, EXPORT_HEADERS);
            CellStyle number = workbook.createCellStyle();
            number.setDataFormat(workbook.createDataFormat().getFormat(NUMBER_FORMAT));

            int r = 1;
            for (OpeningStockDto dto : rows) {
                Row row = sheet.createRow(r);
                int c = 0;
                row.createCell(c++).setCellValue(r);
                text(row, c++, dto.getMinistryName());
                text(row, c++, dto.getOpeningDate() == null ? null : dto.getOpeningDate().format(DATE_FORMAT));
                text(row, c++, dto.getGoodsCategoryName());
                text(row, c++, dto.getGoodsName());
                text(row, c++, dto.getUomName());
                number(row, c++, dto.getQty(), number);
                number(row, c++, dto.getUnitPrice(), number);
                number(row, c++, dto.getTotalValue(), number);
                text(row, c++, dto.getWarehouseName());
                text(row, c++, formatDateTime(dto.getCreatedAt()));
                text(row, c++, dto.getCreatedBy());
                text(row, c++, formatDateTime(dto.getUpdatedAt()));
                text(row, c, dto.getUpdatedBy());
                r++;
            }
            for (int i = 0; i < EXPORT_HEADERS.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi xuất danh sách tồn kho ban đầu Bộ/Ngành: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel", e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // File mẫu
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * File mẫu {@code bn-ton-kho_mau.xlsx}: sheet {@code Mau} (8 cột, trường bắt buộc có " (*)") + 4 sheet tham chiếu.
     *
     * @param ministries      [Mã, Tên]
     * @param goodsCategories [Mã, Tên]
     * @param goods           [Mã hàng, Tên hàng, Mã loại hàng, Tên loại hàng]
     * @param warehouses      [Mã, Tên, Kho cha]
     */
    public byte[] buildTemplate(List<String[]> ministries, List<String[]> goodsCategories, List<String[]> goods,
                                List<String[]> warehouses) {
        ImportColumn[] columns = ImportColumn.values();
        String[] headers = new String[columns.length];
        for (int i = 0; i < columns.length; i++) {
            headers[i] = columns[i].templateLabel();
        }
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet template = workbook.createSheet(SHEET_TEMPLATE);
            writeHeader(workbook, template, headers);
            // Cột Text: giữ số 0 đầu của mã ("0101") và ngày gõ "25/10/2026" không bị Excel đổi theo vùng miền máy.
            CellStyle text = workbook.createCellStyle();
            text.setDataFormat(workbook.createDataFormat().getFormat("@"));
            for (int i = 0; i < columns.length; i++) {
                if (columns[i] != ImportColumn.QTY && columns[i] != ImportColumn.UNIT_PRICE) {
                    template.setDefaultColumnStyle(i, text);
                }
                template.autoSizeColumn(i);
            }
            referenceSheet(workbook, SHEET_MINISTRY, new String[]{"Mã", "Tên"}, ministries);
            referenceSheet(workbook, SHEET_GOODS_CATEGORY, new String[]{"Mã", "Tên"}, goodsCategories);
            referenceSheet(workbook, SHEET_GOODS, new String[]{"Mã hàng", "Tên hàng", "Mã loại hàng", "Tên loại hàng"}, goods);
            referenceSheet(workbook, SHEET_WAREHOUSE, new String[]{"Mã", "Tên", "Kho cha"}, warehouses);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi sinh file mẫu nhập tồn kho ban đầu Bộ/Ngành: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể sinh file mẫu", e);
        }
    }

    private static void referenceSheet(Workbook workbook, String name, String[] headers, List<String[]> rows) {
        Sheet sheet = workbook.createSheet(name);
        writeHeader(workbook, sheet, headers);
        int r = 1;
        for (String[] values : rows) {
            Row row = sheet.createRow(r++);
            for (int c = 0; c < values.length; c++) {
                text(row, c, values[c]);
            }
        }
        for (int i = 0; i < headers.length; i++) {
            sheet.autoSizeColumn(i);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Đọc file nhập
    // ---------------------------------------------------------------------------------------------------------------

    public static boolean isSupported(String fileName) {
        String ext = extension(fileName);
        return "xlsx".equals(ext) || "xls".equals(ext);
    }

    /**
     * Đọc sheet {@code Mau} (không có thì sheet đầu tiên): dòng 1 là tiêu đề, bỏ dòng trống hoàn toàn.
     *
     * @throws ImportException khi thiếu cột bắt buộc / file quá lớn / không đọc được
     */
    public List<ImportRow> read(byte[] content) {
        try (InputStream is = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(is)) {
            return readSheet(dataSheet(workbook));
        } catch (ImportException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("Lỗi đọc file nhập tồn kho ban đầu Bộ/Ngành: {}", e.getMessage(), e);
            throw new ImportException("openingStock.import.file.unreadable");
        }
    }

    private List<ImportRow> readSheet(Sheet sheet) {
        if (sheet.getLastRowNum() > MAX_SHEET_ROWS) {
            throw new ImportException("openingStock.import.file.tooManyRows", String.valueOf(MAX_IMPORT_ROWS));
        }
        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        Map<Integer, ImportColumn> columns = mapImportColumns(sheet.getRow(0), formatter);
        requireRequiredColumns(columns);

        List<ImportRow> rows = new ArrayList<>();
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Map<ImportColumn, String> cells = readCells(sheet.getRow(r), columns, formatter);
            if (cells.isEmpty()) {
                continue; // dòng không tồn tại hoặc trống hoàn toàn
            }
            if (rows.size() >= MAX_IMPORT_ROWS) {
                throw new ImportException("openingStock.import.file.tooManyRows", String.valueOf(MAX_IMPORT_ROWS));
            }
            rows.add(new ImportRow(r, r, cells)); // số dòng hiển thị = thứ tự dòng dữ liệu (dòng đầu sau tiêu đề = 1)
        }
        return rows;
    }

    /** Chỉ số cột trong sheet → cột nhập đã nhận diện theo tiêu đề; tiêu đề lạ hoặc trùng bị bỏ qua. */
    private static Map<Integer, ImportColumn> mapImportColumns(Row headerRow, DataFormatter formatter) {
        Map<Integer, ImportColumn> columns = new LinkedHashMap<>();
        if (headerRow == null) {
            return columns;
        }
        for (int c = 0; c < headerRow.getLastCellNum(); c++) {
            ImportColumn column = ImportColumn.BY_KEY.get(headerKey(cellText(headerRow.getCell(c), null, formatter)));
            if (column != null && !columns.containsValue(column)) {
                columns.put(c, column);
            }
        }
        return columns;
    }

    private static void requireRequiredColumns(Map<Integer, ImportColumn> columns) {
        List<String> missing = new ArrayList<>();
        for (ImportColumn column : ImportColumn.values()) {
            if (column.required && !columns.containsValue(column)) {
                missing.add(column.label);
            }
        }
        if (!missing.isEmpty()) {
            throw new ImportException("openingStock.import.header.missing", String.join(", ", missing));
        }
    }

    /** Các ô có chữ của một dòng, theo cột đã nhận diện; dòng null hoặc trống thì trả map rỗng. */
    private static Map<ImportColumn, String> readCells(Row row, Map<Integer, ImportColumn> columns,
                                                       DataFormatter formatter) {
        Map<ImportColumn, String> cells = new EnumMap<>(ImportColumn.class);
        if (row == null) {
            return cells;
        }
        for (Map.Entry<Integer, ImportColumn> entry : columns.entrySet()) {
            String text = cellText(row.getCell(entry.getKey()), entry.getValue(), formatter);
            if (!text.isBlank()) {
                cells.put(entry.getValue(), text);
            }
        }
        return cells;
    }

    /**
     * Chữ của một ô. Ô ngày kiểu Date của Excel ở cột Thời điểm chốt → {@code dd/MM/yyyy}; ô số → số dạng thường (số lẻ
     * ghi dấu phẩy thập phân để service báo "không phải số nguyên" thay vì nhầm dấu chấm thành phân tách hàng nghìn).
     */
    private static String cellText(Cell cell, ImportColumn column, DataFormatter formatter) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        if (type == CellType.NUMERIC) {
            if (column == ImportColumn.OPENING_DATE || DateUtil.isCellDateFormatted(cell)) {
                LocalDateTime value = cell.getLocalDateTimeCellValue();
                return value == null ? "" : value.toLocalDate().format(DATE_FORMAT);
            }
            BigDecimal value = BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros();
            String plain = value.toPlainString();
            return value.scale() > 0 ? plain.replace('.', ',') : plain;
        }
        if (type == CellType.STRING) {
            return cell.getStringCellValue().trim();
        }
        return formatter.formatCellValue(cell).trim();
    }

    // ---------------------------------------------------------------------------------------------------------------
    // File "kết quả nhập"
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Nguyên file gốc + cột "Ghi chú lỗi" ở cuối sheet dữ liệu (dòng nhập được để trống). File đã có cột này (nhập lại file
     * kết quả) thì ghi đè vào chính cột đó.
     *
     * @param errorsByRowIndex chỉ số dòng trong sheet (0-based) → lỗi của dòng
     */
    public byte[] buildResult(byte[] content, Map<Integer, String> errorsByRowIndex) {
        try (InputStream is = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(is);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = dataSheet(workbook);
            Row header = sheet.getRow(0) == null ? sheet.createRow(0) : sheet.getRow(0);
            int errorCol = findErrorColumn(header, new DataFormatter(Locale.ROOT));
            header.createCell(errorCol).setCellValue(ERROR_COLUMN);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                writeRowError(sheet, r, errorCol, errorsByRowIndex.get(r));
            }
            sheet.autoSizeColumn(errorCol);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi dựng file kết quả nhập tồn kho ban đầu Bộ/Ngành: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể dựng file kết quả nhập", e);
        }
    }

    /** Cột "Ghi chú lỗi" đã có (nhập lại file kết quả) thì dùng lại; chưa có thì thêm vào cuối. */
    private static int findErrorColumn(Row header, DataFormatter formatter) {
        for (int c = 0; c < header.getLastCellNum(); c++) {
            if (headerKey(ERROR_COLUMN).equals(headerKey(cellText(header.getCell(c), null, formatter)))) {
                return c;
            }
        }
        return Math.max(header.getLastCellNum(), 0);
    }

    /** Ghi lỗi của dòng {@code r} vào cột lỗi; dòng không lỗi thì xóa ô lỗi cũ (nếu có). */
    private static void writeRowError(Sheet sheet, int r, int errorCol, String error) {
        Row row = sheet.getRow(r);
        if (row == null && error == null) {
            return;
        }
        Row target = row == null ? sheet.createRow(r) : row;
        if (error != null) {
            target.createCell(errorCol).setCellValue(error);
            return;
        }
        Cell old = target.getCell(errorCol);
        if (old != null) {
            target.removeCell(old);
        }
    }

    /** Đuôi file kết quả giữ đúng định dạng file gốc (.xls ghi lại bằng HSSF). */
    public static String resultFileName(byte[] content) {
        try (InputStream is = new ByteArrayInputStream(content); Workbook workbook = WorkbookFactory.create(is)) {
            return workbook instanceof HSSFWorkbook ? "bn-ton-kho_ket-qua-nhap.xls" : "bn-ton-kho_ket-qua-nhap.xlsx";
        } catch (IOException e) {
            return "bn-ton-kho_ket-qua-nhap.xlsx";
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tiện ích
    // ---------------------------------------------------------------------------------------------------------------

    private static Sheet dataSheet(Workbook workbook) {
        Sheet sheet = workbook.getSheet(SHEET_TEMPLATE);
        return sheet != null ? sheet : workbook.getSheetAt(0);
    }

    /** Khóa so nhãn: bỏ " (*)", gộp khoảng trắng, không phân biệt hoa thường. */
    static String headerKey(String text) {
        if (text == null) {
            return "";
        }
        return text.replace("(*)", "").replace('\u00A0', ' ').trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String extension(String fileName) {
        if (fileName == null || fileName.lastIndexOf('.') < 0) {
            return "";
        }
        return fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    }

    private static void writeHeader(Workbook workbook, Sheet sheet, String[] headers) {
        CellStyle style = workbook.createCellStyle();
        Font bold = workbook.createFont();
        bold.setBold(true);
        style.setFont(bold);
        Row row = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = row.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
        }
    }

    private static void text(Row row, int col, String value) {
        row.createCell(col).setCellValue(value == null ? "" : value);
    }

    private static void number(Row row, int col, BigDecimal value, CellStyle style) {
        Cell cell = row.createCell(col);
        if (value != null) {
            cell.setCellValue(value.doubleValue());
            cell.setCellStyle(style);
        }
    }

    private static String formatDateTime(LocalDateTime value) {
        return value == null ? null : value.format(DATE_TIME_FORMAT);
    }

    /** Ngày theo {@code dd/MM/yyyy} — dùng chung cho thông báo của service. */
    static String formatDate(LocalDate value) {
        return value == null ? "" : value.format(DATE_FORMAT);
    }
}
