package com.fis.category.util;

import com.fis.category.entity.RegulationType;
import com.fis.category.enums.StandardType;

import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;

import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import org.springframework.stereotype.Component;
import java.io.ByteArrayOutputStream;

import java.io.IOException;
import java.io.InputStream;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

import java.util.ArrayList;
import java.util.HashMap;

import java.util.List;
import java.util.Map;

import java.util.regex.Pattern;

/**

 * Utility class để xử lý import/export Excel cho RegulationType

 */

@Component

public class RegulationTypeExcelUtil {
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_-]+$");

    private static final Pattern MULTI_SPACE_PATTERN = Pattern.compile("\\s+");

    private static final String MSG_FILE_EMPTY = "regulationType.validation.file.empty";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MessageHelper messageHelper;

    public RegulationTypeExcelUtil(MessageHelper messageHelper) {
        this.messageHelper = messageHelper;
    }

    private static class HeaderColumnMapping {
        int colDocCode = -1;

        int colStandardType = -1;

        int colStandardTypeOther = -1;

        int colSymbol = -1;

        int colDocName = -1;

        int colGoodsClass = -1;

        int colIssuerCode = -1;

        int colIssuedDate = -1;

        int colEffectiveDate = -1;

        int colCircularNo = -1;

        int colCircularEffectiveDate = -1;

        int colCircularIssuerCode = -1;

        int colNote = -1;
    }

    private HeaderColumnMapping buildHeaderColumnMapping(Row headerRow) {
        HeaderColumnMapping mapping = new HeaderColumnMapping();

        int lastCellNum = headerRow.getLastCellNum();

        for (int c = 0; c < lastCellNum; c++) {
            String val = getCellValueAsString(headerRow.getCell(c));

            if (val != null && !val.trim().isEmpty()) {
                String norm = MULTI_SPACE_PATTERN.matcher(val.toLowerCase().replace("*", "").replace("(", "").replace(")", "")).replaceAll(" ").trim();

                mapHeaderColumn(norm, c, mapping);
            }
        }

        validateRequiredColumns(mapping);

        return mapping;
    }

    private void validateRequiredColumns(HeaderColumnMapping mapping) {
        List<String> missingCols = new ArrayList<>();

        if (mapping.colDocCode < 0) {
            missingCols.add("Mã tài liệu");
        }

        if (mapping.colStandardType < 0) {
            missingCols.add("Loại tài liệu");
        }

        if (mapping.colSymbol < 0) {
            missingCols.add("Số/Ký hiệu");
        }

        if (mapping.colDocName < 0) {
            missingCols.add("Tên văn bản");
        }

        if (mapping.colIssuerCode < 0) {
            missingCols.add("Cơ quan ban hành");
        }

        if (mapping.colIssuedDate < 0) {
            missingCols.add("Ngày ban hành");
        }

        if (mapping.colEffectiveDate < 0) {
            missingCols.add("Ngày có hiệu lực");
        }

        if (!missingCols.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(

                    "regulationType.validation.file.missingRequiredColumns",

                    String.join(", ", missingCols)

            ));
        }
    }

    private boolean isInstructionRow(Row row) {
        if (row == null) {
            return false;
        }

        for (int c = 0; c < row.getLastCellNum(); c++) {
            Cell cell = row.getCell(c);

            if (cell != null && cell.getCellType() == CellType.STRING) {
                String val = cell.getStringCellValue();

                if (val != null) {
                    String norm = val.toLowerCase();

                    if (norm.contains("người dùng tự nhập") || norm.contains("không trùng mã đã có") || norm.contains("lấy theo sheet dm")) {
                        return true;
                    }
                }
            }
        }

        return false;
    }

    private void mapHeaderColumn(String norm, int colIndex, HeaderColumnMapping mapping) {
        if (norm.contains("mã") && !norm.contains("loại") && (norm.contains("tài liệu") || norm.contains("văn bản"))) {
            mapping.colDocCode = colIndex;
        } else if (norm.contains("loại tài liệu") && norm.contains("khác")) {
            mapping.colStandardTypeOther = colIndex;
        } else if (norm.contains("loại tài liệu")) {
            mapping.colStandardType = colIndex;
        } else if (norm.contains("ký hiệu") || norm.contains("số/ký hiệu")) {
            mapping.colSymbol = colIndex;
        } else if (norm.contains("tên") && (norm.contains("văn bản") || norm.contains("tài liệu"))) {
            mapping.colDocName = colIndex;
        } else if (norm.contains("loại hàng")) {
            mapping.colGoodsClass = colIndex;
        } else {
            mapSecondaryHeaderColumn(norm, colIndex, mapping);
        }
    }

    private void mapSecondaryHeaderColumn(String norm, int colIndex, HeaderColumnMapping mapping) {
        if (norm.contains("hiệu lực") && (norm.contains("tt") || norm.contains("thông tư"))) {
            mapping.colCircularEffectiveDate = colIndex;
        } else if (norm.contains("hiệu lực") && (norm.contains("ngày") || norm.contains("date"))) {
            mapping.colEffectiveDate = colIndex;
        } else if (norm.contains("ban hành") && (norm.contains("ngày") || norm.contains("date"))) {
            mapping.colIssuedDate = colIndex;
        } else if (norm.contains("số") && norm.contains("thông tư")) {
            mapping.colCircularNo = colIndex;
        } else if (norm.contains("đơn vị") && norm.contains("ban hành")) {
            mapping.colCircularIssuerCode = colIndex;
        } else if (norm.contains("cơ quan")) {
            mapping.colIssuerCode = colIndex;
        } else if (norm.contains("ghi chú")) {
            mapping.colNote = colIndex;
        }
    }

    /**

     * Parse Excel file để import dữ liệu

     *

     * @param inputStream Excel file input stream

     * @param issuerMapping Map<name, code> để map "Bộ Tài chính" → "BTC"

     * @return Map {"rows": List<Map>, "errors": List<Map>}

     */

    public Map<String, Object> parseImportFile(InputStream inputStream, Map<String, String> issuerMapping) throws IOException {
        List<Map<String, Object>> rows = new ArrayList<>();

        List<Map<String, Object>> errors = new ArrayList<>();

        try (Workbook workbook = WorkbookFactory.create(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new ValidationException(messageHelper.getMessage(MSG_FILE_EMPTY));
            }

            Sheet sheet = workbook.getSheetAt(0);

            int lastRowNum = sheet.getLastRowNum();

            if (lastRowNum < 0) {
                throw new ValidationException(messageHelper.getMessage(MSG_FILE_EMPTY));
            }

            int headerRowIndex = resolveHeaderRowIndex(sheet);

            Row headerRow = sheet.getRow(headerRowIndex);

            if (headerRow == null) {
                throw new ValidationException(messageHelper.getMessage(MSG_FILE_EMPTY));
            }

            HeaderColumnMapping colMap = buildHeaderColumnMapping(headerRow);

            int totalDataRowsFound = 0;

            for (int i = headerRowIndex + 1; i <= lastRowNum; i++) {
                Row row = sheet.getRow(i);

                if (row == null || isRowEmpty(row) || isInstructionRow(row)) {
                    continue;
                }

                totalDataRowsFound++;

                int displayRowNumber = i + 1;

                try {
                    Map<String, Object> rowData = parseRow(row, displayRowNumber, issuerMapping, colMap);

                    rows.add(rowData);
                } catch (Exception e) {
                    Map<String, Object> error = new HashMap<>();

                    error.put("row", displayRowNumber);

                    error.put("message", e.getMessage());

                    errors.add(error);
                }
            }

            if (totalDataRowsFound == 0) {
                throw new ValidationException(messageHelper.getMessage(MSG_FILE_EMPTY));
            }
        }

        Map<String, Object> result = new HashMap<>();

        result.put("rows", rows);

        result.put("errors", errors);

        return result;
    }

    /**

     * Parse một dòng dữ liệu từ Excel

     *

     * @param row Excel row

     * @param rowNumber Số dòng (để báo lỗi)

     * @param issuerMapping Map<name, code> để map "Bộ Tài chính" → "BTC"

     * @param colMap Mapping vị trí các cột

     */

    private Map<String, Object> parseRow(Row row, int rowNumber, Map<String, String> issuerMapping, HeaderColumnMapping colMap) {
        Map<String, Object> data = new HashMap<>();

        data.put("docCode", parseDocCode(row, colMap.colDocCode));

        parseStandardType(row, colMap.colStandardType, colMap.colStandardTypeOther, data);

        data.put("symbol", parseSymbol(row, colMap.colSymbol));

        data.put("docName", parseDocName(row, colMap.colDocName));

        parseGoodsClass(row, colMap.colGoodsClass, data);

        data.put("issuerCode", parseIssuerCode(row, colMap.colIssuerCode, issuerMapping));

        parseDates(row, colMap.colIssuedDate, colMap.colEffectiveDate, data);

        parseCircularInfo(row, colMap, issuerMapping, data);

        parseNote(row, colMap.colNote, data);

        data.put("rowNumber", rowNumber);

        return data;
    }

    private String parseDocCode(Row row, int colDocCode) {
        String docCode = colDocCode >= 0 ? getCellValueAsString(row.getCell(colDocCode)) : null;

        if (docCode == null || docCode.trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.required"));
        }

        String cleanDocCode = docCode.trim();

        if (cleanDocCode.length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.maxLength", 100));
        }

        if (!CODE_PATTERN.matcher(cleanDocCode).matches()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docCode.pattern"));
        }

        return cleanDocCode;
    }

    private void parseStandardType(Row row, int colStandardType, int colStandardTypeOther, Map<String, Object> data) {
        String standardType = colStandardType >= 0 ? getCellValueAsString(row.getCell(colStandardType)) : null;

        if (standardType == null || standardType.trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardType.required"));
        }

        StandardType parsedType;

        try {
            parsedType = StandardType.fromString(standardType.trim(), messageHelper);
        } catch (IllegalArgumentException e) {
            throw new ValidationException(e.getMessage());
        }

        data.put("standardType", parsedType.name());

        if (parsedType == StandardType.Khac) {
            String standardTypeOther = colStandardTypeOther >= 0 ? getCellValueAsString(row.getCell(colStandardTypeOther)) : null;

            if (standardTypeOther == null || standardTypeOther.trim().isEmpty()) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardTypeOther.required"));
            }

            String cleanOther = standardTypeOther.trim();

            if (cleanOther.length() > 100) {
                throw new ValidationException(messageHelper.getMessage("regulationType.validation.standardTypeOther.maxLength", 100));
            }

            data.put("standardTypeOther", cleanOther);
        }
    }

    private String parseSymbol(Row row, int colSymbol) {
        String symbol = colSymbol >= 0 ? getCellValueAsString(row.getCell(colSymbol)) : null;

        if (symbol == null || symbol.trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.symbol.required"));
        }

        String cleanSymbol = symbol.trim();

        if (cleanSymbol.length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.symbol.maxLength", 100));
        }

        return cleanSymbol;
    }

    private String parseDocName(Row row, int colDocName) {
        String docName = colDocName >= 0 ? getCellValueAsString(row.getCell(colDocName)) : null;

        if (docName == null || docName.trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docName.required"));
        }

        String cleanDocName = docName.trim();

        if (cleanDocName.length() > 255) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.docName.maxLength", 255));
        }

        return cleanDocName;
    }

    private void parseGoodsClass(Row row, int colGoodsClass, Map<String, Object> data) {
        if (colGoodsClass >= 0) {
            String goodsClass = getCellValueAsString(row.getCell(colGoodsClass));

            if (goodsClass != null && !goodsClass.trim().isEmpty()) {
                data.put("goodClassName", goodsClass.replace('\u00A0', ' ').trim());
            }
        }
    }

    private String parseIssuerCode(Row row, int colIssuerCode, Map<String, String> issuerMapping) {
        String issuerCodeOrName = colIssuerCode >= 0 ? getCellValueAsString(row.getCell(colIssuerCode)) : null;

        if (issuerCodeOrName == null || issuerCodeOrName.trim().isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.issuerCode.required"));
        }

        String issuerCode = issuerCodeOrName.replace('\u00A0', ' ').trim();

        if (issuerMapping != null) {
            String mapped = findMappedIssuer(issuerCode, issuerMapping);

            if (mapped != null) {
                return mapped;
            }
        }

        return issuerCode;
    }

    private String findMappedIssuer(String cleanIssuer, Map<String, String> issuerMapping) {
        String mapped = issuerMapping.get(cleanIssuer);

        if (mapped != null) {
            return mapped;
        }

        String targetNfc = java.text.Normalizer.normalize(cleanIssuer, java.text.Normalizer.Form.NFC);

        for (Map.Entry<String, String> entry : issuerMapping.entrySet()) {
            if (java.text.Normalizer.normalize(entry.getKey(), java.text.Normalizer.Form.NFC).equalsIgnoreCase(targetNfc)) {
                return entry.getValue();
            }
        }

        return null;
    }

    private void parseDates(Row row, int colIssuedDate, int colEffectiveDate, Map<String, Object> data) {
        LocalDate issuedDate = colIssuedDate >= 0 ? getCellValueAsDate(row.getCell(colIssuedDate)) : null;

        if (issuedDate == null) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.issuedDate.required"));
        }

        data.put("issuedDate", issuedDate.atStartOfDay());

        LocalDate effectiveDate = colEffectiveDate >= 0 ? getCellValueAsDate(row.getCell(colEffectiveDate)) : null;

        if (effectiveDate == null) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.effectiveDate.required"));
        }

        data.put("effectiveDate", effectiveDate.atStartOfDay());

        if (effectiveDate.isBefore(issuedDate)) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.effectiveDate.beforeIssuedDate"));
        }
    }

    private void parseCircularInfo(Row row, HeaderColumnMapping colMap, Map<String, String> issuerMapping, Map<String, Object> data) {
        parseCircularNo(row, colMap.colCircularNo, data);

        parseCircularEffectiveDate(row, colMap.colCircularEffectiveDate, data);

        parseCircularIssuerCode(row, colMap.colCircularIssuerCode, issuerMapping, data);
    }

    private void parseCircularNo(Row row, int colCircularNo, Map<String, Object> data) {
        if (colCircularNo < 0) {
            return;
        }

        String circularNo = getCellValueAsString(row.getCell(colCircularNo));

        if (circularNo == null || circularNo.trim().isEmpty()) {
            return;
        }

        String trimmed = circularNo.trim();

        if (trimmed.length() > 100) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.circularNo.maxLength", 100));
        }

        data.put("circularNo", trimmed);
    }

    private void parseCircularEffectiveDate(Row row, int colCircularEffectiveDate, Map<String, Object> data) {
        if (colCircularEffectiveDate < 0) {
            return;
        }

        LocalDate circularEffectiveDate = getCellValueAsDate(row.getCell(colCircularEffectiveDate));

        if (circularEffectiveDate != null) {
            data.put("circularEffectiveDate", circularEffectiveDate.atStartOfDay());
        }
    }

    private void parseCircularIssuerCode(Row row, int colCircularIssuerCode, Map<String, String> issuerMapping, Map<String, Object> data) {
        if (colCircularIssuerCode < 0) {
            return;
        }

        String circularIssuer = getCellValueAsString(row.getCell(colCircularIssuerCode));

        if (circularIssuer == null || circularIssuer.trim().isEmpty()) {
            return;
        }

        String cleanIssuer = circularIssuer.replace('\u00A0', ' ').trim();

        if (issuerMapping != null) {
            String mapped = findMappedIssuer(cleanIssuer, issuerMapping);

            if (mapped != null) {
                cleanIssuer = mapped;
            }
        }

        data.put("circularIssuerCode", cleanIssuer);
    }

    private void parseNote(Row row, int colNote, Map<String, Object> data) {
        if (colNote >= 0) {
            String note = getCellValueAsString(row.getCell(colNote));

            if (note != null && !note.trim().isEmpty()) {
                String cleanNote = note.trim();

                if (cleanNote.length() > 1000) {
                    throw new ValidationException(messageHelper.getMessage("regulationType.validation.note.maxLength", 1000));
                }

                data.put("note", cleanNote);
            }
        }
    }

    /**

     * Kiểm tra row có rỗng không

     */

    private boolean isRowEmpty(Row row) {
        if (row == null) {
            return true;
        }

        short lastCell = row.getLastCellNum();

        if (lastCell <= 0) {
            return true;
        }

        for (int cellNum = 0; cellNum < lastCell; cellNum++) {
            Cell cell = row.getCell(cellNum);

            if (cell != null && cell.getCellType() != CellType.BLANK) {
                String value = getCellValueAsString(cell);

                if (value != null && !value.trim().isEmpty()) {
                    return false;
                }
            }
        }

        return true;
    }

    /**

     * Đọc giá trị cell dưới dạng String

     */

    private String getCellValueAsString(Cell cell) {
        if (cell == null) {
            return null;
        }

        switch (cell.getCellType()) {
            case STRING:

                return cell.getStringCellValue();

            case NUMERIC:

                if (DateUtil.isCellDateFormatted(cell)) {
                    LocalDate date = cell.getLocalDateTimeCellValue().toLocalDate();

                    return DATE_FORMATTER.format(date);
                }

                double numValue = cell.getNumericCellValue();

                if (numValue == (long) numValue) {
                    return String.valueOf((long) numValue);
                }

                return String.valueOf(numValue);

            case BOOLEAN:

                return String.valueOf(cell.getBooleanCellValue());

            case FORMULA:

                return cell.getCellFormula();

            default:

                return null;
        }
    }

    /**

     * Đọc giá trị cell dưới dạng LocalDate

     */

    private LocalDate getCellValueAsDate(Cell cell) {
        if (cell == null) {
            return null;
        }

        try {
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            } else if (cell.getCellType() == CellType.STRING) {
                String dateStr = cell.getStringCellValue().trim();

                if (!dateStr.isEmpty()) {
                    return LocalDate.parse(dateStr, DATE_FORMATTER);
                }
            }
        } catch (Exception e) {
            throw new ValidationException(messageHelper.getMessage("regulationType.validation.dateTime.format"));
        }

        return null;
    }

        /**

     * Generate Excel template file với 4 sheets bám sát đặc tả và file biểu mẫu tham chiếu Bieu-mau-Nhap-danh-muc-QCVN-TCVN.xlsx:

     * Sheet 1: QCVN-TCVN (dữ liệu nhập: header 13 cột + dòng 2 ghi chú hướng dẫn + dòng 3 dữ liệu mẫu)

     * Sheet 2: DM Loại tài liệu (TCVN, QCVN, Luat, NghiDinh, ThongTu, QuyetDinh, Khac)

     * Sheet 3: DM Cơ quan ban hành (8 bộ: BKHCN, BCT, BTC, BQP, BCA, BNNPTNT, BYT, BGTVT)

     * Sheet 4: DM Đơn vị ban hành (CP, BTC, BKHCN, BCT, BNNPTNT, BYT, BQP, BCA, BGTVT, TCDTNN)

     *

     * @return byte[] - Excel file content

     */

    public byte[] generateTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            // 1. Sheet "QCVN-TCVN"

            Sheet mainSheet = workbook.createSheet("QCVN-TCVN");

            String[] headers = {
                    "Mã tài liệu (*)",

                    "Mã loại tài liệu (*)",

                    "Loại tài liệu (Khác)",

                    "Số/Ký hiệu (*)",

                    "Mã cơ quan ban hành (*)",

                    "Tên văn bản (*)",

                    "Mã loại hàng áp dụng",

                    "Ngày ban hành (*)",

                    "Ngày có hiệu lực (*)",

                    "Số thông tư",

                    "Ngày hiệu lực TT",

                    "Mã đơn vị ban hành",

                    "Ghi chú"
            };

            String[] instructions = {
                    "Người dùng tự nhập (≤ 100 ký tự). Không trùng mã đã có trên danh mục (kể cả Hết hiệu lực), không trùng dòng khác trong file.",

                    "Lấy theo sheet DM Loại tài liệu (mã cố định của màn). Hệ thống tự điền Loại tài liệu.",

                    "Bắt buộc khi Mã loại tài liệu = Khac; người dùng tự nhập (≤ 100 ký tự). Loại khác → bỏ qua.",

                    "Người dùng tự nhập (≤ 100 ký tự).",

                    "Lấy theo sheet DM Cơ quan ban hành (8 bộ, trùng mã Danh mục dùng chung ISSUINGBODY). Hệ thống tự điền Cơ quan ban hành.",

                    "Người dùng tự nhập (≤ 255 ký tự).",

                    "Mã loại hàng hóa ở sheet DM Loại hàng hóa (VD: 01, BQP-05); để trống nếu không gắn.",

                    "Người dùng tự nhập (ngày dd/mm/yyyy).",

                    "Người dùng tự nhập (ngày dd/mm/yyyy), phải ≥ Ngày ban hành.",

                    "Người dùng tự nhập (≤ 100 ký tự).",

                    "Người dùng tự nhập (ngày dd/mm/yyyy).",

                    "Lấy theo Danh mục dùng chung ISSUINGBODY (sheet DM Đơn vị ban hành). Hệ thống tự điền Đơn vị ban hành.",

                    "Người dùng tự nhập (≤ 1000 ký tự). Trạng thái (Hiệu lực), Ngày cập nhật, Người cập nhật: hệ thống tự ghi; Tài liệu đính kèm bổ sung trên form."
            };

            String[] sampleRow = {
                    "QCVN_0100",

                    "QCVN",

                    "",

                    "QCVN 18:2026/BTC",

                    "BTC",

                    "Quy chuẩn kỹ thuật quốc gia đối với muối ăn dự trữ quốc gia",

                    "01",

                    "15/09/2026",

                    "01/01/2027",

                    "Thông tư 99/2026/TT-BTC",

                    "01/01/2027",

                    "TCDTNN",

                    "Dòng ví dụ"
            };

            CellStyle headerStyle = createHeaderStyle(workbook);

            CellStyle instructionStyle = createInstructionStyle(workbook);

            CellStyle dataStyle = createDataStyle(workbook);

            // Row 0: Headers

            Row headerRow = mainSheet.createRow(0);

            headerRow.setHeightInPoints(26);

            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);

                cell.setCellValue(headers[i]);

                cell.setCellStyle(headerStyle);
            }

            // Row 1: Instructions

            Row instructionRow = mainSheet.createRow(1);

            instructionRow.setHeightInPoints(55);

            for (int i = 0; i < instructions.length; i++) {
                Cell cell = instructionRow.createCell(i);

                cell.setCellValue(instructions[i]);

                cell.setCellStyle(instructionStyle);
            }

            // Row 2: Sample row

            Row sampleDataRow = mainSheet.createRow(2);

            sampleDataRow.setHeightInPoints(22);

            for (int i = 0; i < sampleRow.length; i++) {
                Cell cell = sampleDataRow.createCell(i);

                cell.setCellValue(sampleRow[i]);

                cell.setCellStyle(dataStyle);
            }

            int[] colWidths = {22, 22, 24, 24, 26, 38, 24, 22, 22, 24, 22, 24, 30};

            for (int i = 0; i < colWidths.length; i++) {
                mainSheet.setColumnWidth(i, colWidths[i] * 256);
            }

            // 2. Sheet "DM Loại tài liệu"

            createReferenceSheet(workbook, "DM Loại tài liệu", "Mã (cột B)", "Loại tài liệu", new String[][]{
                    {"TCVN", "TCVN"},

                    {"QCVN", "QCVN"},

                    {"Luat", "Luật"},

                    {"NghiDinh", "Nghị định"},

                    {"ThongTu", "Thông tư"},

                    {"QuyetDinh", "Quyết định"},

                    {"Khac", "Khác"}
            }, headerStyle, dataStyle);

            // 3. Sheet "DM Cơ quan ban hành"

            createReferenceSheet(workbook, "DM Cơ quan ban hành", "Mã (cột E)", "Cơ quan ban hành", new String[][]{
                    {"BKHCN", "Bộ Khoa học và Công nghệ"},

                    {"BCT", "Bộ Công Thương"},

                    {"BTC", "Bộ Tài chính"},

                    {"BQP", "Bộ Quốc phòng"},

                    {"BCA", "Bộ Công an"},

                    {"BNNPTNT", "Bộ Nông nghiệp và Phát triển nông thôn"},

                    {"BYT", "Bộ Y tế"},

                    {"BGTVT", "Bộ Giao thông vận tải"}
            }, headerStyle, dataStyle);

            // 4. Sheet "DM Đơn vị ban hành"

            createReferenceSheet(workbook, "DM Đơn vị ban hành", "Mã (cột L)", "Đơn vị ban hành", new String[][]{
                    {"CP", "Chính phủ"},

                    {"BTC", "Bộ Tài chính"},

                    {"BKHCN", "Bộ Khoa học và Công nghệ"},

                    {"BCT", "Bộ Công Thương"},

                    {"BNNPTNT", "Bộ Nông nghiệp và Phát triển nông thôn"},

                    {"BYT", "Bộ Y tế"},

                    {"BQP", "Bộ Quốc phòng"},

                    {"BCA", "Bộ Công an"},

                    {"BGTVT", "Bộ Giao thông vận tải"},

                    {"TCDTNN", "Tổng cục Dự trữ Nhà nước"}
            }, headerStyle, dataStyle);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

            workbook.write(outputStream);

            return outputStream.toByteArray();
        }
    }

    private void createReferenceSheet(Workbook workbook, String sheetName, String col1Header, String col2Header,

                                      String[][] rows, CellStyle headerStyle, CellStyle dataStyle) {
        Sheet sheet = workbook.createSheet(sheetName);

        Row headerRow = sheet.createRow(0);

        headerRow.setHeightInPoints(24);

        Cell cell0 = headerRow.createCell(0);

        cell0.setCellValue(col1Header);

        cell0.setCellStyle(headerStyle);

        Cell cell1 = headerRow.createCell(1);

        cell1.setCellValue(col2Header);

        cell1.setCellStyle(headerStyle);

        int rowNum = 1;

        for (String[] r : rows) {
            Row row = sheet.createRow(rowNum++);

            row.setHeightInPoints(20);

            Cell c0 = row.createCell(0);

            c0.setCellValue(r[0]);

            c0.setCellStyle(dataStyle);

            Cell c1 = row.createCell(1);

            c1.setCellValue(r[1]);

            c1.setCellStyle(dataStyle);
        }

        sheet.setColumnWidth(0, 20 * 256);

        sheet.setColumnWidth(1, 40 * 256);
    }

    private CellStyle createInstructionStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();

        font.setItalic(true);

        font.setColor(IndexedColors.GREY_50_PERCENT.getIndex());

        font.setFontHeightInPoints((short) 10);

        style.setFont(font);

        style.setWrapText(true);

        style.setVerticalAlignment(VerticalAlignment.TOP);

        style.setBorderBottom(BorderStyle.THIN);

        style.setBorderTop(BorderStyle.THIN);

        style.setBorderLeft(BorderStyle.THIN);

        style.setBorderRight(BorderStyle.THIN);

        return style;
    }

    private CellStyle createDataStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();

        font.setFontHeightInPoints((short) 11);

        style.setFont(font);

        style.setVerticalAlignment(VerticalAlignment.CENTER);

        style.setBorderBottom(BorderStyle.THIN);

        style.setBorderTop(BorderStyle.THIN);

        style.setBorderLeft(BorderStyle.THIN);

        style.setBorderRight(BorderStyle.THIN);

        return style;
    }

    /**

     * Export danh sách RegulationType ra Excel

     *

     * @param data List<RegulationType>

     * @param codeToNameMapping Map code → name để xuất name thay vì code (VD: "BTC" → "Bộ Tài chính")

     * @return byte[] - Excel file content

     */

    public byte[] exportData(List<RegulationType> data, Map<String, String> codeToNameMapping) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("RegulationType");

            String[] headers = {
                    "Mã tài liệu", "Loại tài liệu", "Số/Ký hiệu", "Tên văn bản", "Loại hàng áp dụng", "Cơ quan ban hành",

                    "Ngày ban hành (dd/MM/yyyy)", "Ngày hiệu lực (dd/MM/yyyy)", "Số thông tư",

                    "Ngày hiệu lực TT (dd/MM/yyyy)", "Đơn vị ban hành", "Ngày cập nhật (dd/MM/yyyy)",

                    "Người cập nhật", "Trạng thái", "Ghi chú"
            };

            writeExportTitleRow(sheet, workbook, headers.length);

            writeExportHeaderRow(sheet, workbook, headers);

            writeExportDataRows(sheet, workbook, data, codeToNameMapping);

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();

            workbook.write(outputStream);

            return outputStream.toByteArray();
        }
    }

    private void writeExportTitleRow(Sheet sheet, Workbook workbook, int columnCount) {
        Row titleRow = sheet.createRow(0);

        titleRow.setHeightInPoints(28);

        Cell titleCell = titleRow.createCell(0);

        titleCell.setCellValue("Danh mục QCVN – TCVN");

        CellStyle titleStyle = workbook.createCellStyle();

        Font titleFont = workbook.createFont();

        titleFont.setBold(true);

        titleFont.setFontHeightInPoints((short) 14);

        titleStyle.setFont(titleFont);

        titleStyle.setAlignment(HorizontalAlignment.CENTER);

        titleStyle.setVerticalAlignment(VerticalAlignment.CENTER);

        titleCell.setCellStyle(titleStyle);

        sheet.addMergedRegion(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, columnCount - 1));
    }

    private void writeExportHeaderRow(Sheet sheet, Workbook workbook, String[] headers) {
        Row headerRow = sheet.createRow(1);

        headerRow.setHeightInPoints(22);

        CellStyle headerStyle = createHeaderStyle(workbook);

        for (int i = 0; i < headers.length; i++) {
            Cell cell = headerRow.createCell(i);

            cell.setCellValue(headers[i]);

            cell.setCellStyle(headerStyle);

            sheet.setColumnWidth(i, 20 * 256);
        }
    }

    private void writeExportDataRows(Sheet sheet, Workbook workbook, List<RegulationType> data, Map<String, String> codeToNameMapping) {
        if (data == null) {
            return;
        }

        CellStyle dateStyle = createDateStyle(workbook);

        int rowNum = 2;

        for (RegulationType item : data) {
            Row row = sheet.createRow(rowNum++);

            writeRegulationTypeRow(row, item, codeToNameMapping, dateStyle);
        }
    }

    private void writeRegulationTypeRow(Row row, RegulationType item, Map<String, String> codeToNameMapping, CellStyle dateStyle) {
        row.createCell(0).setCellValue(item.getDocCode() != null ? item.getDocCode() : "");

        row.createCell(1).setCellValue(resolveStandardTypeLabel(item));

        row.createCell(2).setCellValue(item.getSymbol() != null ? item.getSymbol() : "");

        row.createCell(3).setCellValue(item.getDocName() != null ? item.getDocName() : "");

        row.createCell(4).setCellValue(item.getGoodClassName() != null ? item.getGoodClassName() : "");

        row.createCell(5).setCellValue(resolveIssuerDisplayName(item.getIssuerCode(), codeToNameMapping));

        setDateCellValue(row.createCell(6), item.getIssuedDate(), dateStyle);

        setDateCellValue(row.createCell(7), item.getEffectiveDate(), dateStyle);

        row.createCell(8).setCellValue(item.getCircularNo() != null ? item.getCircularNo() : "");

        setDateCellValue(row.createCell(9), item.getCircularEffectiveDate(), dateStyle);

        row.createCell(10).setCellValue(resolveIssuerDisplayName(item.getCircularIssuerCode(), codeToNameMapping));

        setDateCellValue(row.createCell(11), item.getUpdatedAt(), dateStyle);

        row.createCell(12).setCellValue(item.getUpdatedBy() != null ? item.getUpdatedBy() : "");

        String statusLabel = (item.getStatus() != null && item.getStatus() == 1) ? "Hiệu lực" : "Hết hiệu lực";

        row.createCell(13).setCellValue(statusLabel);

        row.createCell(14).setCellValue(item.getNote() != null ? item.getNote() : "");
    }

    private String resolveStandardTypeLabel(RegulationType item) {
        if (item.getStandardType() == null) {
            return "";
        }

        if (item.getStandardType() == StandardType.Khac && item.getStandardTypeOther() != null) {
            return item.getStandardTypeOther();
        }

        return item.getStandardType().getLabel();
    }

    private String resolveIssuerDisplayName(String issuerCode, Map<String, String> codeToNameMapping) {
        if (issuerCode == null) {
            return "";
        }

        if (codeToNameMapping != null && codeToNameMapping.containsKey(issuerCode)) {
            return codeToNameMapping.get(issuerCode);
        }

        return issuerCode;
    }

    private void setDateCellValue(Cell cell, java.time.LocalDateTime dateTime, CellStyle dateStyle) {
        if (dateTime != null) {
            cell.setCellValue(dateTime);

            cell.setCellStyle(dateStyle);
        }
    }

    /**

     * Create header cell style

     */

    private CellStyle createHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();

        font.setBold(true);

        font.setFontHeightInPoints((short) 11);

        style.setFont(font);

        style.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());

        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);

        style.setBorderBottom(BorderStyle.THIN);

        style.setBorderTop(BorderStyle.THIN);

        style.setBorderLeft(BorderStyle.THIN);

        style.setBorderRight(BorderStyle.THIN);

        style.setAlignment(HorizontalAlignment.CENTER);

        style.setVerticalAlignment(VerticalAlignment.CENTER);

        return style;
    }

    /**

     * Create date cell style

     */

    private CellStyle createDateStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();

        DataFormat format = workbook.createDataFormat();

        style.setDataFormat(format.getFormat("dd/MM/yyyy"));

        return style;
    }

    /**

     * Tạo file Excel log kết quả import: giữ nguyên các cột gốc và thêm cột "Kết quả import" ở cuối.

     * Cột này ghi rõ: "Thành công" (xanh) hoặc "Lỗi: <chi tiết>" (đỏ).

     *

     * @param originalFileBytes File Excel ban đầu người dùng upload

     * @param rowResults Map<rowNumber (1-based), message>

     * @return byte[] - Nội dung file Excel log

     */

    public byte[] generateImportLogExcel(byte[] originalFileBytes, Map<Integer, String> rowResults) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(new java.io.ByteArrayInputStream(originalFileBytes))) {
            Sheet sheet = workbook.getSheetAt(0);

            int headerRowIndex = resolveHeaderRowIndex(sheet);

            Row headerRow = sheet.getRow(headerRowIndex);

            if (headerRow == null) {
                return new byte[0];
            }

            int logCol = headerRow.getLastCellNum();

            if (logCol < 0) {
                logCol = 10;
            }

            // Header style cho cột log

            CellStyle headerStyle = createHeaderStyle(workbook);

            Cell headerCell = headerRow.createCell(logCol);

            headerCell.setCellValue("Kết quả import");

            headerCell.setCellStyle(headerStyle);

            CellStyle successStyle = createLogStatusStyle(workbook, IndexedColors.GREEN.getIndex());

            CellStyle errorStyle = createLogStatusStyle(workbook, IndexedColors.RED.getIndex());

            errorStyle.setWrapText(true);

            writeImportLogRows(sheet, headerRowIndex, logCol, rowResults, successStyle, errorStyle);

            sheet.autoSizeColumn(logCol);

            if (sheet.getColumnWidth(logCol) < 30 * 256) {
                sheet.setColumnWidth(logCol, 35 * 256);
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();

            workbook.write(baos);

            return baos.toByteArray();
        }
    }

    private int resolveHeaderRowIndex(Sheet sheet) {
        Row row0 = sheet.getRow(0);

        if (row0 != null) {
            String firstCellVal = getCellValueAsString(row0.getCell(0));

            if (firstCellVal != null && firstCellVal.trim().contains("Danh mục QCVN")) {
                return 1;
            }
        }

        return 0;
    }

    private CellStyle createLogStatusStyle(Workbook workbook, short colorIndex) {
        CellStyle style = workbook.createCellStyle();

        Font font = workbook.createFont();

        font.setColor(colorIndex);

        font.setBold(true);

        style.setFont(font);

        style.setBorderTop(BorderStyle.THIN);

        style.setBorderBottom(BorderStyle.THIN);

        style.setBorderLeft(BorderStyle.THIN);

        style.setBorderRight(BorderStyle.THIN);

        return style;
    }

    private void writeImportLogRows(Sheet sheet, int headerRowIndex, int logCol, Map<Integer, String> rowResults,

                                    CellStyle successStyle, CellStyle errorStyle) {
        int lastRowNum = sheet.getLastRowNum();

        for (int i = headerRowIndex + 1; i <= lastRowNum; i++) {
            Row row = sheet.getRow(i);

            if (row == null || isRowEmpty(row)) {
                continue;
            }

            int rowNumber = i + 1;

            Cell logCell = row.createCell(logCol);

            String msg = rowResults.get(rowNumber);

            writeLogStatusCell(logCell, msg, successStyle, errorStyle);
        }
    }

    private void writeLogStatusCell(Cell logCell, String msg, CellStyle successStyle, CellStyle errorStyle) {
        if (msg == null || msg.startsWith("Thành công")) {
            logCell.setCellValue(msg != null ? msg : "Thành công");

            logCell.setCellStyle(successStyle);
        } else {
            logCell.setCellValue(msg.startsWith("Lỗi:") ? msg : "Lỗi: " + msg);

            logCell.setCellStyle(errorStyle);
        }
    }
}
