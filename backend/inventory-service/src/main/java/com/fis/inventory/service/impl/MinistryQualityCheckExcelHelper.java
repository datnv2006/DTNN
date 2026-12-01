package com.fis.inventory.service.impl;

import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Đọc, tạo file mẫu và xuất Excel cho kết quả kiểm tra chất lượng Bộ/ngành. */
@Slf4j
@Component
public class MinistryQualityCheckExcelHelper {

    static final int MAX_IMPORT_ROWS = 5_000;
    static final int MAX_CELL_CHARS = 5_000;
    static final String ERROR_HEADER = "Ghi chú lỗi";

    enum Column {
        MINISTRY_CODE("Bộ/Ngành", true, true),
        GOODS_CATEGORY_CODE("Mã Danh mục hàng", true, true),
        GOODS_CODE("Mã hàng", true, true),
        WAREHOUSE_CODE("Mã Kho dự trữ", true, true),
        INSPECTION_KIND("Loại kiểm tra chất lượng", true, true),
        CHECK_DATE("Ngày kiểm tra", true, true),
        INSPECTOR_NAME("Người kiểm tra", true, true),
        MINUTES_NO("Số biên bản kiểm tra", true, true),
        CHECK_RESULT("Kết quả kiểm tra", true, true),
        STATUS_DESC("Mô tả trạng thái", true, false),
        NOTE("Ghi chú", false, false);

        private final String header;
        private final boolean required;
        private final boolean markRequired;

        Column(String header, boolean required, boolean markRequired) {
            this.header = header;
            this.required = required;
            this.markRequired = markRequired;
        }
    }

    record ImportRow(int lineNumber, Map<Column, String> cells) {
        String get(Column column) {
            return cells.getOrDefault(column, "");
        }
    }

    record ReferenceSheets(
            List<List<String>> ministries,
            List<List<String>> categories,
            List<List<String>> goods,
            List<List<String>> warehouses,
            List<List<String>> inspectionKinds) {
    }

    record ExportRow(
            String ministryCode,
            String ministryName,
            String goodsCategoryCode,
            String goodsCategoryName,
            String goodsCode,
            String goodsName,
            String uom,
            String warehouseCode,
            String warehouseName,
            String inspectionKindCode,
            String inspectionKindName,
            String checkDate,
            String inspectorName,
            String minutesNo,
            String checkResult,
            String statusDesc,
            String note,
            String updatedBy,
            String updatedAt) {
    }

    private static final String[] IMPORT_HEADERS = Arrays.stream(Column.values())
            .map(column -> column.markRequired ? column.header + " (*)" : column.header)
            .toArray(String[]::new);
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter
            .ofPattern("dd/MM/uuuu")
            .withResolverStyle(ResolverStyle.STRICT);
    private static final String[] EXPORT_HEADERS = {
            "Mã Bộ/Ngành", "Tên Bộ/Ngành",
            "Mã Danh mục hàng", "Tên Danh mục hàng",
            "Mã hàng", "Tên hàng", "Đơn vị tính",
            "Mã Kho dự trữ", "Tên Kho dự trữ",
            "Mã Loại kiểm tra", "Loại kiểm tra chất lượng",
            "Ngày kiểm tra", "Người kiểm tra", "Số biên bản kiểm tra",
            "Kết quả kiểm tra", "Mô tả trạng thái", "Ghi chú",
            "Người cập nhật", "Ngày cập nhật"
    };

    public byte[] buildTemplate(ReferenceSheets references) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet data = workbook.createSheet("Mau");
            writeHeader(workbook, data, IMPORT_HEADERS);
            for (int i = 0; i < IMPORT_HEADERS.length; i++) {
                data.setColumnWidth(i, Math.min(20_000, Math.max(4_000, IMPORT_HEADERS[i].length() * 300)));
            }
            writeReferenceSheet(workbook, "Bo-Nganh", List.of("Mã Bộ/Ngành", "Tên Bộ/Ngành"), references.ministries());
            writeReferenceSheet(workbook, "Danh-muc-hang-DTQG",
                    List.of("Mã Bộ/Ngành", "Mã Danh mục hàng", "Tên Danh mục hàng"), references.categories());
            writeReferenceSheet(workbook, "Ten-hang",
                    List.of("Mã Danh mục hàng", "Mã hàng", "Tên hàng", "Đơn vị tính"), references.goods());
            writeReferenceSheet(workbook, "Kho-du-tru",
                    List.of("Mã Bộ/Ngành", "Mã Kho dự trữ", "Tên Kho dự trữ"), references.warehouses());
            writeReferenceSheet(workbook, "Loai-Kiem-Tra",
                    List.of("Mã Loại kiểm tra", "Loại kiểm tra chất lượng"), references.inspectionKinds());
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            log.error("Không thể tạo file mẫu kiểm tra chất lượng Bộ/ngành", e);
            throw new IllegalStateException("Không thể tạo file mẫu Excel.", e);
        }
    }

    public byte[] export(List<ExportRow> rows) {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Ket-qua-kiem-tra");
            writeHeader(workbook, sheet, EXPORT_HEADERS);
            int rowNumber = 1;
            for (ExportRow item : rows) {
                Row row = sheet.createRow(rowNumber++);
                List<String> values = List.of(
                        text(item.ministryCode()), text(item.ministryName()),
                        text(item.goodsCategoryCode()), text(item.goodsCategoryName()),
                        text(item.goodsCode()), text(item.goodsName()), text(item.uom()),
                        text(item.warehouseCode()), text(item.warehouseName()),
                        text(item.inspectionKindCode()), text(item.inspectionKindName()),
                        text(item.checkDate()), text(item.inspectorName()), text(item.minutesNo()),
                        text(item.checkResult()), text(item.statusDesc()), text(item.note()),
                        text(item.updatedBy()), text(item.updatedAt()));
                for (int column = 0; column < values.size(); column++) {
                    row.createCell(column).setCellValue(values.get(column));
                }
            }
            for (int column = 0; column < EXPORT_HEADERS.length; column++) {
                sheet.autoSizeColumn(column);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            log.error("Không thể xuất danh sách kiểm tra chất lượng Bộ/ngành", e);
            throw new IllegalStateException("Không thể xuất file Excel.", e);
        }
    }

    public List<ImportRow> read(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException("Vui lòng chọn file Excel.");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new ValidationException("Chỉ chấp nhận file Excel định dạng .xlsx.");
        }

        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheet("Mau");
            if (sheet == null) {
                throw new ValidationException("File Excel thiếu sheet Mau.");
            }
            Row header = sheet.getRow(0);
            if (header == null) {
                throw new ValidationException("File Excel thiếu dòng tiêu đề.");
            }
            Map<Integer, Column> columns = locateColumns(header);
            List<ImportRow> rows = new ArrayList<>();
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            for (int index = 1; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null || isBlank(row, formatter, evaluator)) {
                    continue;
                }
                if (rows.size() >= MAX_IMPORT_ROWS) {
                    throw new ValidationException("File vượt quá " + MAX_IMPORT_ROWS + " dòng dữ liệu.");
                }
                Map<Column, String> values = new EnumMap<>(Column.class);
                for (Map.Entry<Integer, Column> entry : columns.entrySet()) {
                    Cell cell = row.getCell(entry.getKey());
                    String value = cellText(cell, entry.getValue(), formatter, evaluator);
                    if (value.length() > MAX_CELL_CHARS) {
                        throw new ValidationException("Dòng " + (index + 1) + ": ô dữ liệu quá dài.");
                    }
                    values.put(entry.getValue(), value.trim());
                }
                rows.add(new ImportRow(index + 1, values));
            }
            if (rows.isEmpty()) {
                throw new ValidationException("File không có dữ liệu.");
            }
            return rows;
        } catch (ValidationException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("Không đọc được file import kiểm tra chất lượng Bộ/ngành '{}'", filename, e);
            throw new ValidationException("Không đọc được file Excel: " + e.getMessage());
        }
    }

    public byte[] appendErrors(MultipartFile original, Map<Integer, String> errorsByLine) {
        try (Workbook workbook = WorkbookFactory.create(original.getInputStream());
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.getSheet("Mau");
            if (sheet == null) {
                throw new ValidationException("File Excel thiếu sheet Mau.");
            }
            Row header = sheet.getRow(0);
            int errorColumn = -1;
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            for (int index = 0; index < header.getLastCellNum(); index++) {
                if (normalize(formatter.formatCellValue(header.getCell(index))).equals(normalize(ERROR_HEADER))) {
                    errorColumn = index;
                    break;
                }
            }
            if (errorColumn < 0) {
                errorColumn = header.getLastCellNum();
            }
            header.createCell(errorColumn).setCellValue(ERROR_HEADER);
            for (int rowIndex = 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row != null) {
                    row.createCell(errorColumn).setCellValue(errorsByLine.getOrDefault(rowIndex + 1, ""));
                }
            }
            sheet.autoSizeColumn(errorColumn);
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException e) {
            log.error("Không thể tạo file kết quả import kiểm tra chất lượng Bộ/ngành", e);
            throw new IllegalStateException("Không thể tạo file kết quả nhập Excel.", e);
        }
    }

    private Map<Integer, Column> locateColumns(Row header) {
        Map<Integer, Column> columns = new HashMap<>();
        Map<Column, Integer> seen = new EnumMap<>(Column.class);
        DataFormatter formatter = new DataFormatter(Locale.ROOT);
        for (int index = 0; index < header.getLastCellNum(); index++) {
            String value = formatter.formatCellValue(header.getCell(index)).trim();
            if (value.isEmpty()) {
                continue;
            }
            if (normalize(value).equals(normalize(ERROR_HEADER))) {
                continue;
            }
            Column matched = null;
            for (Column column : Column.values()) {
                if (normalizeHeader(value).equals(normalize(column.header))) {
                    matched = column;
                    break;
                }
            }
            if (matched == null) {
                throw new ValidationException("File chưa đúng định dạng: cột không hợp lệ \"" + value + "\".");
            }
            if (seen.putIfAbsent(matched, index) != null) {
                throw new ValidationException("File chưa đúng định dạng: tiêu đề \"" + matched.header + "\" bị lặp.");
            }
            columns.put(index, matched);
        }
        List<String> missing = Arrays.stream(Column.values())
                .filter(column -> column.required && !seen.containsKey(column))
                .map(column -> column.header + " (*)")
                .toList();
        if (!missing.isEmpty()) {
            throw new ValidationException("File chưa đúng định dạng. Thiếu cột bắt buộc: "
                    + String.join(", ", missing));
        }
        return columns;
    }

    private String cellText(Cell cell, Column column, DataFormatter formatter, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }
        if (column == Column.CHECK_DATE && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                && DateUtil.isCellDateFormatted(cell)) {
            try {
                return DateUtil.getLocalDateTime(cell.getNumericCellValue()).toLocalDate().toString();
            } catch (RuntimeException e) {
                return formatter.formatCellValue(cell, evaluator);
            }
        }
        return formatter.formatCellValue(cell, evaluator);
    }

    private boolean isBlank(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        for (int index = 0; index < row.getLastCellNum(); index++) {
            if (!formatter.formatCellValue(row.getCell(index), evaluator).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private void writeReferenceSheet(Workbook workbook, String name, List<String> headers, List<List<String>> rows) {
        Sheet sheet = workbook.createSheet(name);
        writeHeader(workbook, sheet, headers.toArray(String[]::new));
        int index = 1;
        for (List<String> values : rows) {
            Row row = sheet.createRow(index++);
            for (int column = 0; column < headers.size(); column++) {
                row.createCell(column).setCellValue(column < values.size() ? text(values.get(column)) : "");
            }
        }
        for (int column = 0; column < headers.size(); column++) {
            sheet.autoSizeColumn(column);
        }
    }

    private void writeHeader(Workbook workbook, Sheet sheet, String[] headers) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        Row row = sheet.createRow(0);
        for (int column = 0; column < headers.length; column++) {
            Cell cell = row.createCell(column);
            cell.setCellValue(headers[column]);
            cell.setCellStyle(style);
        }
        sheet.createFreezePane(0, 1);
    }

    private String normalizeHeader(String value) {
        return normalize(value.replace("(*)", "").replace("*", ""));
    }

    static String normalizeValue(String value) {
        return normalize(value);
    }

    static LocalDate parseDate(String value) {
        String normalized = value == null ? "" : value.trim();
        try {
            return LocalDate.parse(normalized, DATE_FORMAT);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalDate.parse(normalized, DateTimeFormatter.ISO_LOCAL_DATE);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("Ngày không hợp lệ.");
            }
        }
    }

    private static String normalize(String value) {
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D');
        return normalized.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }
}
