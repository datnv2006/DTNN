package com.fis.inventory.service.impl;

import com.fis.common.model.response.FieldErrorDetail;
import com.fis.core.exception.BadRequestException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.openxml4j.exceptions.OpenXML4JException;
import org.apache.poi.openxml4j.opc.OPCPackage;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.util.XMLHelper;
import org.apache.poi.xssf.eventusermodel.XSSFReader;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Iterator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * Nhập từ file Excel cho cả Nhập và Xuất hàng Bộ/Ngành: khớp danh mục CHỈ theo Mã, kiểm tra bằng đúng bộ luật của form
 * (cùng cách diễn đạt lỗi, một dòng nhiều lỗi nối bằng "; "), dòng lỗi không chặn cả file, trả file "kết quả nhập" =
 * nguyên file gốc + cột "Ghi chú lỗi".
 */
@Slf4j
@Component
@RequiredArgsConstructor
class MinistryFileProcessor {

    private static final int MAX_ROWS = 2000;
    private static final String UNREADABLE_KEY = "ministry.file.unreadable";
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    /** Mã không khớp danh mục: id không thể trùng khóa thật, để bộ luật chung báo "không thuộc ..." thay vì "Vui lòng nhập". */
    private static final Long NOT_FOUND = -1L;
    private static final List<DateTimeFormatter> DATE_FORMATS = List.of(
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT),
            DateTimeFormatter.ISO_LOCAL_DATE);
    private static final Pattern GROUPED_NUMBER = Pattern.compile("\\d{1,3}([.,]\\d{3})+");

    private final MinistryRecordValidator validator;
    private final MinistryExcelHelper excel;
    private final MessageHelper messageHelper;

    /** Kết quả một lượt nhập; {@code errorFileBase64} null khi mọi dòng đều nhập được. */
    record Outcome(int total, int success, int failed, String errorFileBase64) {
    }

    /**
     * @param writer ghi từng dòng (mỗi dòng một transaction); ngoại lệ nghiệp vụ của nó là lỗi của đúng dòng đó
     */
    Outcome process(MultipartFile file, MinistryDirection direction, Consumer<MinistryRecord> writer) {
        checkFile(file);
        MinistryCheckContext ctx = validator.context(direction);
        byte[] bytes = readBytes(file);
        // Đếm dòng bằng SAX TRƯỚC khi dựng DOM: file nhiều dòng/zip-bomb bị chặn mà không tốn bộ nhớ.
        assertRowLimit(bytes);
        try (Workbook book = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = book.getSheetAt(0);
            checkHeader(sheet.getRow(0), excel.templateHeaders(direction));
            if (sheet.getLastRowNum() > MAX_ROWS) {
                throw new BadRequestException(messageHelper.getMessage("ministry.file.tooManyRows", String.valueOf(MAX_ROWS)));
            }
            int total = 0;
            Map<Integer, String> errors = new LinkedHashMap<>();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (isBlank(row)) {
                    continue;
                }
                total++;
                String error = importRow(row, ctx, writer);
                if (error != null) {
                    errors.put(i, error);
                }
            }
            String errorFile = errors.isEmpty() ? null : errorFile(book, errors);
            log.info("Nhập {} Bộ/Ngành từ file: {}/{} dòng, {} lỗi", direction, total - errors.size(), total, errors.size());
            return new Outcome(total, total - errors.size(), errors.size(), errorFile);
        } catch (BadRequestException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            // Chỉ tới đây khi chưa ghi dòng nào (mở/đọc file, tiêu đề): lỗi từng dòng đã được bắt riêng trong importRow.
            log.warn("Không đọc được file nhập {} Bộ/Ngành", direction, e);
            throw new BadRequestException(messageHelper.getMessage(UNREADABLE_KEY));
        }
    }

    /** Dựng file kết quả; nếu lỗi thì vẫn trả kết quả (các dòng hợp lệ đã ghi), chỉ không kèm file lỗi. */
    private String errorFile(Workbook book, Map<Integer, String> errors) {
        try {
            return Base64.getEncoder().encodeToString(excel.withErrors(book, errors));
        } catch (IOException | RuntimeException e) {
            log.error("Không dựng được file kết quả nhập sau khi đã ghi các dòng hợp lệ", e);
            return null;
        }
    }

    /**
     * Trả thông báo lỗi của dòng (các lỗi nối bằng "; "), hoặc null nếu dòng đã được ghi. Mọi lỗi của MỘT dòng (đọc, kiểm
     * tra, ghi) đều thành lỗi của dòng đó — không làm hỏng cả file khi các dòng trước đã được ghi.
     */
    private String importRow(Row row, MinistryCheckContext ctx, Consumer<MinistryRecord> writer) {
        try {
            return importRowChecked(row, ctx, writer);
        } catch (RuntimeException e) {
            log.warn("Lỗi xử lý dòng nhập {} Bộ/Ngành", ctx.direction, e);
            return messageHelper.getMessage("ministry.file.row.writeFailed");
        }
    }

    private String importRowChecked(Row row, MinistryCheckContext ctx, Consumer<MinistryRecord> writer) {
        List<FieldErrorDetail> issues = new ArrayList<>();
        Set<String> parsedBad = new HashSet<>();
        MinistryRecord rec = parse(row, ctx, issues, parsedBad);
        issues.addAll(validator.check(rec, ctx, parsedBad));
        if (!issues.isEmpty()) {
            return MinistryRecordValidator.joinMessages(issues);
        }
        try {
            writer.accept(rec);
            return null;
        } catch (ValidationException | BadRequestException e) {
            return e.getMessage();
        } catch (RuntimeException e) {
            log.warn("Lỗi ghi dòng nhập {} Bộ/Ngành", ctx.direction, e);
            return messageHelper.getMessage("ministry.file.row.writeFailed");
        }
    }

    /**
     * Đọc một dòng. Mã danh mục không khớp được đổi thành giá trị không thể là thành viên để bộ luật chung báo lỗi; ngày
     * và số sai định dạng thì báo tại đây và ghi tên trường vào {@code parsedBad} để không báo thêm "Vui lòng nhập".
     */
    private MinistryRecord parse(Row row, MinistryCheckContext ctx, List<FieldErrorDetail> issues, Set<String> parsedBad) {
        String ministryCode = text(row.getCell(0));
        MinistryOptionDto ministry = find(ctx.ministries(), ministryCode);
        String ministry0 = ministry != null ? ministry.getCode() : emptyToNull(ministryCode);
        LocalDate date = date(row.getCell(1), ctx, issues, parsedBad);
        String methodCode = text(row.getCell(2));
        MinistryOptionDto method = find(ctx.methods(), methodCode);
        String method0 = method != null ? method.getCode() : emptyToNull(methodCode);

        Refs refs = refs(row, ctx, ministry);
        BigDecimal qty = number(row.getCell(5), MinistryRecordValidator.F_QTY, "ministry.field.qty", issues, parsedBad);
        BigDecimal price = number(row.getCell(6), MinistryRecordValidator.F_PRICE, "ministry.field.unitPrice", issues,
                parsedBad);
        return new MinistryRecord(ministry0, date, method0, refs.categoryId(), refs.goodsId(), qty, price,
                refs.warehouseId(), emptyToNull(text(row.getCell(8))));
    }

    /** Khoá danh mục phụ thuộc Bộ/Ngành của một dòng: Nhóm hàng, Tên hàng, Kho. */
    private record Refs(Long categoryId, Long goodsId, Long warehouseId) { }

    private Refs refs(Row row, MinistryCheckContext ctx, MinistryOptionDto ministry) {
        if (ministry == null) {
            // Bộ/Ngành không khớp: các cột phụ thuộc không đối chiếu được, chỉ báo lỗi Bộ/Ngành.
            return new Refs(notFoundUnlessEmpty(text(row.getCell(3))), notFoundUnlessEmpty(text(row.getCell(4))),
                    notFoundUnlessEmpty(text(row.getCell(7))));
        }
        String categoryCode = text(row.getCell(3));
        MinistryOptionDto category = find(ctx.categories(ministry.getCode()), categoryCode);
        String goodsCode = text(row.getCell(4));
        MinistryOptionDto goods = category == null ? null : find(ctx.goods(category.getId()), goodsCode);
        String warehouseCode = text(row.getCell(7));
        return new Refs(idOrNotFound(category, categoryCode), idOrNotFound(goods, goodsCode),
                findWarehouse(ctx.warehouses(ministry.getCode()), warehouseCode));
    }

    private static Long idOrNotFound(MinistryOptionDto option, String code) {
        return option != null ? option.getId() : notFoundUnlessEmpty(code);
    }

    private static Long notFoundUnlessEmpty(String code) {
        return code.isEmpty() ? null : NOT_FOUND;
    }

    private static Long findWarehouse(List<QualityOptionDto> warehouses, String code) {
        if (code.isEmpty()) {
            return null;
        }
        return warehouses.stream().filter(w -> w.getCode() != null && w.getCode().equalsIgnoreCase(code))
                .map(QualityOptionDto::getValue).findFirst().orElse(NOT_FOUND);
    }

    private static MinistryOptionDto find(List<MinistryOptionDto> options, String code) {
        return code.isEmpty() ? null : options.stream()
                .filter(o -> o.getCode() != null && o.getCode().equalsIgnoreCase(code)).findFirst().orElse(null);
    }

    /** Ô ngày của Excel, hoặc chữ {@code dd/MM/yyyy} / {@code yyyy-MM-dd}; ô trống để bộ luật chung báo "Vui lòng nhập". */
    private LocalDate date(Cell cell, MinistryCheckContext ctx, List<FieldErrorDetail> issues, Set<String> parsedBad) {
        if (cell == null || cell.getCellType() == CellType.BLANK || text(cell).isEmpty()) {
            return null;
        }
        try {
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
            return parseDate(text(cell));
        } catch (DateTimeParseException | IllegalStateException e) {
            String label = messageHelper.getMessage(ctx.direction.messagePrefix + ".field.date");
            issues.add(FieldErrorDetail.builder().field(ctx.direction.dateField).code("INVALID_FORMAT")
                    .message(messageHelper.getMessage("ministry.file.date.format", label)).build());
            parsedBad.add(ctx.direction.dateField);
            return null;
        }
    }

    private static LocalDate parseDate(String raw) {
        DateTimeParseException last = null;
        for (DateTimeFormatter format : DATE_FORMATS) {
            try {
                return LocalDate.parse(raw, format);
            } catch (DateTimeParseException e) {
                last = e;
            }
        }
        throw Objects.requireNonNull(last, "DATE_FORMATS rỗng");
    }

    /** Số; chấp nhận dấu . hoặc , phân tách hàng nghìn. Số lẻ vẫn trả về để bộ luật chung báo "phải là số nguyên". */
    private BigDecimal number(Cell cell, String field, String labelKey, List<FieldErrorDetail> issues,
                              Set<String> parsedBad) {
        String raw = text(cell);
        if (raw.isEmpty()) {
            return null;
        }
        try {
            String plain = GROUPED_NUMBER.matcher(raw).matches() ? raw.replaceAll("[.,]", "") : raw;
            return new BigDecimal(plain);
        } catch (NumberFormatException e) {
            String label = messageHelper.getMessage(labelKey);
            issues.add(FieldErrorDetail.builder().field(field).code("MUST_BE_INTEGER")
                    .message(messageHelper.getMessage("ministry.validation.number.integer", label)).build());
            parsedBad.add(field);
            return null;
        }
    }

    private static String text(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (cell.getCellType()) {
            case NUMERIC -> BigDecimal.valueOf(cell.getNumericCellValue()).stripTrailingZeros().toPlainString();
            case STRING -> cell.getStringCellValue().trim();
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    private static String emptyToNull(String s) {
        return s == null || s.isEmpty() ? null : s;
    }

    private static boolean isBlank(Row row) {
        if (row == null) {
            return true;
        }
        for (int c = 0; c < MinistryExcelHelper.TEMPLATE_COLUMNS; c++) {
            if (!text(row.getCell(c)).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            log.warn("Không đọc được file nhập Bộ/Ngành", e);
            throw new BadRequestException(messageHelper.getMessage(UNREADABLE_KEY));
        }
    }

    /** Dòng lớn nhất của sheet đầu (SAX, dừng ngay khi vượt) &gt; tiêu đề + {@link #MAX_ROWS} ⇒ 400. */
    private void assertRowLimit(byte[] bytes) {
        try (OPCPackage pkg = OPCPackage.open(new ByteArrayInputStream(bytes))) {
            XSSFReader reader = new XSSFReader(pkg);
            Iterator<InputStream> sheets = reader.getSheetsData();
            if (!sheets.hasNext()) {
                return;
            }
            try (InputStream sheet = sheets.next()) {
                XMLReader xml = XMLHelper.newXMLReader();
                xml.setContentHandler(new RowLimitHandler(MAX_ROWS + 1));
                xml.parse(new InputSource(sheet));
            }
        } catch (RowLimitExceeded e) {
            throw new BadRequestException(messageHelper.getMessage("ministry.file.tooManyRows", String.valueOf(MAX_ROWS)));
        } catch (IOException | OpenXML4JException | SAXException | javax.xml.parsers.ParserConfigurationException | RuntimeException e) {
            log.warn("File nhập Bộ/Ngành không hợp lệ", e);
            throw new BadRequestException(messageHelper.getMessage(UNREADABLE_KEY));
        }
    }

    /** Vượt số dòng cho phép. */
    private static final class RowLimitExceeded extends SAXException {
    }

    /** Duyệt các thẻ {@code <row>}; ném {@link RowLimitExceeded} khi chỉ số dòng vượt {@code maxRowNumber}. */
    private static final class RowLimitHandler extends DefaultHandler {
        private final int maxRowNumber;
        private int sequence;

        RowLimitHandler(int maxRowNumber) {
            this.maxRowNumber = maxRowNumber;
        }

        @Override
        public void startElement(String uri, String localName, String qName, Attributes atts) throws SAXException {
            if (!"row".equals(localName) && !"row".equals(qName)) {
                return;
            }
            sequence++;
            int number = sequence;
            String r = atts.getValue("r");
            if (r != null && r.matches("\\d{1,9}")) {
                number = Math.max(number, Integer.parseInt(r));
            }
            if (number > maxRowNumber) {
                throw new RowLimitExceeded();
            }
        }
    }

    private void checkHeader(Row header, List<String> expected) {
        for (int c = 0; c < MinistryExcelHelper.REQUIRED_COLUMNS; c++) {
            if (header == null || !expected.get(c).equals(text(header.getCell(c)))) {
                throw new BadRequestException(messageHelper.getMessage("ministry.file.header.invalid"));
            }
        }
    }

    private void checkFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BadRequestException(messageHelper.getMessage("ministry.file.empty"));
        }
        String original = file.getOriginalFilename();
        String name = original == null ? "" : original.toLowerCase(Locale.ROOT);
        if (!name.endsWith(".xlsx")) {
            throw new BadRequestException(messageHelper.getMessage("ministry.file.notXlsx"));
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BadRequestException(messageHelper.getMessage("ministry.file.tooLarge"));
        }
    }
}
