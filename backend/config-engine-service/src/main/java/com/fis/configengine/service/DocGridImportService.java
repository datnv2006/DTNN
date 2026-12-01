package com.fis.configengine.service;

import com.fis.configengine.dto.DocGridImportResultDto;
import com.fis.configengine.dto.DocGridTemplateRequestDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Nhập dòng lưới từ tệp Excel ({@code DOC_TYPE_GRID.ALLOW_IMPORT_XLS = 1}).
 *
 * <p>Đọc sheet đầu tiên; dòng đầu có chữ là dòng tiêu đề. Tiêu đề khớp cột lưới theo {@code FIELD_KEY} hoặc theo tên hiển thị
 * của cột (không phân biệt hoa thường, dấu, dấu {@code *} bắt buộc) — cùng quy ước "cột theo label hoặc key" của các màn
 * nhập Excel khác. Chỉ ĐỌC và trả giá trị chữ; việc đổi tên hiển thị của ô chọn (kho, hàng hoá…) thành mã do FE làm vì danh
 * sách chọn nằm ở đó, và việc ghi vào CSDL vẫn chỉ xảy ra khi người dùng bấm Lưu.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocGridImportService {

    /** Số dòng dữ liệu tối đa một lần nhập. */
    public static final int MAX_ROWS = 1000;
    /** Dung lượng tệp tối đa. */
    public static final long MAX_BYTES = 10L * 1024 * 1024;

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");
    private static final Pattern NON_ALNUM = Pattern.compile("[^a-z0-9]+");

    private final DocTypeRepository docTypeRepository;
    private final DocTypeGridRepository docTypeGridRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final MessageHelper messageHelper;

    public DocGridImportResultDto parse(String docTypeCode, String gridKey, MultipartFile file) {
        validateFile(file);
        DocType docType = findDocType(docTypeCode);
        DocTypeGrid grid = findGrid(docType, gridKey);
        if (grid.getAllowImportXls() == null || grid.getAllowImportXls() != 1) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.notAllowed", grid.getGridKey()));
        }
        Map<String, String> headerToField = headerIndex(docType, grid);

        try (InputStream in = file.getInputStream(); Workbook workbook = WorkbookFactory.create(in)) {
            Sheet sheet = workbook.getSheetAt(0);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            return read(sheet, evaluator, headerToField, grid.getGridKey());
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidationException ve) {
                throw ve;
            }
            log.warn("Không đọc được tệp Excel nhập lưới {}: {}", grid.getGridKey(), e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.unreadable"));
        }
    }

    /** Số sheet / cột tối đa của tệp mẫu (chặn yêu cầu bất thường, không phải giới hạn nghiệp vụ). */
    private static final int TEMPLATE_MAX_SHEETS = 5;
    private static final int TEMPLATE_MAX_COLUMNS = 60;

    /**
     * Ghi tệp mẫu nhập Excel cho lưới bật {@code ALLOW_IMPORT_XLS}: sheet đầu là dòng tiêu đề để nhập (cùng quy ước khớp cột của
     * {@link #parse}), các sheet sau là bảng tra cứu FE gửi kèm (vd danh sách bộ phận theo mặt hàng của phiếu).
     */
    public byte[] template(DocGridTemplateRequestDto request) {
        DocType docType = findDocType(request == null ? null : request.getCode());
        DocTypeGrid grid = findGrid(docType, request.getGridKey());
        if (grid.getAllowImportXls() == null || grid.getAllowImportXls() != 1) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.notAllowed", grid.getGridKey()));
        }
        List<DocGridTemplateRequestDto.Sheet> sheets = request.getSheets() == null ? List.of() : request.getSheets();
        if (sheets.isEmpty() || sheets.size() > TEMPLATE_MAX_SHEETS || sheets.stream().anyMatch(DocGridImportService::invalidSheet)) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.template.invalid"));
        }
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            bold.setFont(font);
            Set<String> usedNames = new HashSet<>();
            for (int i = 0; i < sheets.size(); i++) {
                DocGridTemplateRequestDto.Sheet spec = sheets.get(i);
                writeSheet(workbook.createSheet(sheetName(spec.getName(), i, usedNames)), spec, bold);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.warn("Không ghi được tệp mẫu lưới {}: {}", grid.getGridKey(), e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docGridImport.template.invalid"));
        }
    }

    private static void writeSheet(Sheet sheet, DocGridTemplateRequestDto.Sheet spec, CellStyle bold) {
        writeRow(sheet.createRow(0), spec.getHeaders(), bold);
        List<List<String>> rows = spec.getRows() == null ? List.of() : spec.getRows();
        for (int r = 0; r < rows.size(); r++) {
            writeRow(sheet.createRow(r + 1), rows.get(r) == null ? List.of() : rows.get(r), null);
        }
        for (int c = 0; c < spec.getHeaders().size(); c++) {
            int chars = String.valueOf(spec.getHeaders().get(c)).length() + 4;
            sheet.setColumnWidth(c, Math.clamp(chars, 14, 60) * 256);
        }
    }

    private static boolean invalidSheet(DocGridTemplateRequestDto.Sheet s) {
        return s == null || s.getHeaders() == null || s.getHeaders().isEmpty() || s.getHeaders().size() > TEMPLATE_MAX_COLUMNS
                || (s.getRows() != null && s.getRows().size() > MAX_ROWS);
    }

    private static void writeRow(Row row, List<String> values, CellStyle style) {
        for (int c = 0; c < values.size() && c < TEMPLATE_MAX_COLUMNS; c++) {
            Cell cell = row.createCell(c);
            cell.setCellValue(values.get(c) == null ? "" : values.get(c));
            if (style != null) {
                cell.setCellStyle(style);
            }
        }
    }

    /** Tên sheet hợp lệ của Excel (tối đa 31 ký tự, bỏ ký tự cấm), không trùng. */
    static String sheetName(String raw, int index, Set<String> used) {
        String base = WorkbookUtil.createSafeSheetName(raw == null || raw.isBlank() ? "Sheet" + (index + 1) : raw.trim(), '-');
        String name = base;
        for (int n = 2; !used.add(name.toLowerCase(Locale.ROOT)); n++) {
            String suffix = " (" + n + ")";
            name = base.substring(0, Math.min(base.length(), 31 - suffix.length())) + suffix;
        }
        return name;
    }

    private DocGridImportResultDto read(Sheet sheet, FormulaEvaluator evaluator, Map<String, String> headerToField,
                                        String gridKey) {
        int headerRowNo = findHeaderRowNo(sheet, evaluator);
        if (headerRowNo < 0) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.empty"));
        }
        Row headerRow = sheet.getRow(headerRowNo);

        Map<Integer, String> columnToField = new LinkedHashMap<>();
        List<String> ignored = new ArrayList<>();
        mapHeaderColumns(headerRow, evaluator, headerToField, columnToField, ignored);
        if (columnToField.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.noMatchedColumn",
                    String.join(", ", new java.util.TreeSet<>(headerToField.values()))));
        }

        List<Map<String, String>> rows = readDataRows(sheet, evaluator, headerRowNo, columnToField);
        if (rows.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.empty"));
        }
        log.info("Đọc Excel nhập lưới {}: {} dòng, bỏ qua cột {}", gridKey, rows.size(), ignored);
        return DocGridImportResultDto.builder().rows(rows).ignoredColumns(ignored).build();
    }

    /** Số dòng của dòng đầu tiên có chữ (dòng tiêu đề); -1 nếu sheet trống. */
    private int findHeaderRowNo(Sheet sheet, FormulaEvaluator evaluator) {
        for (int r = sheet.getFirstRowNum(); r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row != null && !isBlank(row, evaluator)) {
                return r;
            }
        }
        return -1;
    }

    private void mapHeaderColumns(Row headerRow, FormulaEvaluator evaluator, Map<String, String> headerToField,
                                  Map<Integer, String> columnToField, List<String> ignored) {
        for (int c = headerRow.getFirstCellNum(); c >= 0 && c < headerRow.getLastCellNum(); c++) {
            String title = cellText(headerRow.getCell(c), evaluator);
            if (title.isBlank()) {
                continue;
            }
            String fieldKey = headerToField.get(normalize(title));
            if (fieldKey == null) {
                ignored.add(title);
            } else {
                columnToField.putIfAbsent(c, fieldKey);
            }
        }
    }

    private List<Map<String, String>> readDataRows(Sheet sheet, FormulaEvaluator evaluator, int headerRowNo,
                                                   Map<Integer, String> columnToField) {
        List<Map<String, String>> rows = new ArrayList<>();
        for (int r = headerRowNo + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null || isBlank(row, evaluator)) {
                continue;
            }
            if (rows.size() >= MAX_ROWS) {
                throw new ValidationException(messageHelper.getMessage("docGridImport.tooManyRows", MAX_ROWS));
            }
            Map<String, String> values = new LinkedHashMap<>();
            columnToField.forEach((col, fieldKey) -> {
                String text = cellText(row.getCell(col), evaluator);
                if (!text.isBlank()) {
                    values.put(fieldKey, text);
                }
            });
            if (!values.isEmpty()) {
                rows.add(values);
            }
        }
        return rows;
    }

    /** Tiêu đề (đã chuẩn hoá) → FIELD_KEY của cột lưới; khớp theo khoá trước, rồi theo tên hiển thị. */
    private Map<String, String> headerIndex(DocType docType, DocTypeGrid grid) {
        List<DocTypeField> cols = docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(f -> f.getStatus() == null || f.getStatus() == 1)
                .filter(f -> f.getGridKey() != null && f.getGridKey().equalsIgnoreCase(grid.getGridKey()))
                .toList();
        Set<String> keys = new HashSet<>();
        cols.forEach(f -> keys.add(f.getFieldKey()));
        Map<String, DocFieldKey> dictionary = new LinkedHashMap<>();
        if (!keys.isEmpty()) {
            docFieldKeyRepository.findByFieldKeyIn(keys).forEach(k -> dictionary.putIfAbsent(k.getFieldKey(), k));
        }

        Map<String, String> index = new LinkedHashMap<>();
        cols.forEach(f -> index.putIfAbsent(normalize(f.getFieldKey()), f.getFieldKey()));
        for (DocTypeField f : cols) {
            String label = firstNonBlank(f.getLabel(), dictionary.containsKey(f.getFieldKey()) ? dictionary.get(f.getFieldKey()).getLabelVi() : null);
            if (label != null) {
                index.putIfAbsent(normalize(label), f.getFieldKey());
            }
        }
        return index;
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.required"));
        }
        String originalFilename = file.getOriginalFilename();
        String name = originalFilename == null ? "" : originalFilename.toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".xlsx") || name.endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.type"));
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.tooLarge", MAX_BYTES / (1024 * 1024)));
        }
    }

    private DocType findDocType(String docTypeCode) {
        if (docTypeCode == null || docTypeCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("businessMinutes.docType.notFound", docTypeCode)));
    }

    private DocTypeGrid findGrid(DocType docType, String gridKey) {
        String key = gridKey == null ? "" : gridKey.trim();
        return docTypeGridRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(g -> g.getStatus() == null || g.getStatus() == 1)
                .filter(g -> g.getGridKey() != null && g.getGridKey().equalsIgnoreCase(key))
                .findFirst()
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage("docGridImport.grid.notFound", gridKey)));
    }

    // ── Giá trị ô ────────────────────────────────────────────────────────────────

    /** Chuẩn hoá tiêu đề để so khớp: bỏ dấu tiếng Việt, hạ chữ thường, bỏ dấu {@code *}/ký tự lạ, gộp khoảng trắng. */
    static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String noMarks = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("")
                .replace('đ', 'd').replace('Đ', 'D');
        return NON_ALNUM.matcher(noMarks.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    /** Chữ của ô: số bỏ đuôi {@code .0}, ngày thành {@code yyyy-MM-dd}, công thức lấy kết quả; ô trống/lỗi là chuỗi rỗng. */
    static String cellText(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? evaluator.evaluateFormulaCell(cell) : cell.getCellType();
        if (type == null) {
            return "";
        }
        return switch (type) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getLocalDateTimeCellValue().toLocalDate().toString()
                    : BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    private static boolean isBlank(Row row, FormulaEvaluator evaluator) {
        for (int c = row.getFirstCellNum(); c >= 0 && c < row.getLastCellNum(); c++) {
            if (!cellText(row.getCell(c), evaluator).isBlank()) {
                return false;
            }
        }
        return true;
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first;
        }
        return second != null && !second.isBlank() ? second : null;
    }
}
