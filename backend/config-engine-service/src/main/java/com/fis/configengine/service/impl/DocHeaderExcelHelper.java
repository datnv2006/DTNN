package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.core.helper.MessageHelper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.beans.PropertyAccessorFactory;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * Ghi file Excel "Xuất danh sách" của màn danh sách biên bản/chứng từ nhập – xuất hàng.
 *
 * <p>Bộ cột bám đúng cột đang hiện trên lưới của FE (STT · Số chứng từ / biên bản · Loại biểu mẫu /
 * chứng từ · Năm KH · Trích yếu · Ngày lập · Trạng thái) để file khớp với những gì người dùng đang
 * nhìn thấy. Tách khỏi service vì đây là chuyện ĐỊNH DẠNG FILE, cùng cách
 * {@code PreservationBookExcelHelper} bên inventory-service.</p>
 *
 * <p>Ghi THEO LUỒNG ({@link SXSSFWorkbook}): service đọc DB từng lô rồi {@link Export#append} dần, các
 * dòng cũ được đẩy xuống file tạm trên đĩa nên bộ nhớ không phình theo số dòng. Vì vậy mỗi lần xuất phải
 * dùng try-with-resources để xóa file tạm.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocHeaderExcelHelper {
    /**
     * @param numeric cột có DATA_TYPE = NUMBER VÀ loại chứng từ bật {@code exportNumericCells} ⇒ ghi ô số (sắp xếp/tính toán được) thay vì chữ
     * @param plain   chỉ có nghĩa khi {@code numeric}: ô số KHÔNG phân cách nghìn (năm, ID, mã số, cột {@code listPlainValueKeys})
     */
    public record ExportColumn(String fieldKey, String label, int width, boolean numeric, boolean plain) {
        public ExportColumn(String fieldKey, String label, int width, boolean numeric) {
            this(fieldKey, label, width, numeric, false);
        }

        public ExportColumn(String fieldKey, String label, int width) {
            this(fieldKey, label, width, false, false);
        }
    }

    /** Đổi giá trị lưu (mã / ID) của một cột thành nhãn hiển thị; trả lại {@code raw} khi không tra được. */
    @FunctionalInterface
    public interface ValueLabeler {
        String label(String fieldKey, String raw, Map<String, String> attrs);

        /**
         * Giá trị lấy từ cột của đầu phiếu (không nằm ở DOC_ATTR, vd Loại kiểm tra lưu ở {@code DOC_HEADER}): chỉ ô chọn mới
         * đổi nhãn. Mặc định giữ nguyên giá trị để các nơi tự dựng labeler không đổi hành vi.
         */
        default String labelHeaderValue(String fieldKey, String raw, Map<String, String> attrs) {
            return raw;
        }
    }

    /** Khoá message của tiêu đề cột — nhãn nằm ở messages*.properties như file export kho (category-service). */
    private static final String[] HEADER_KEYS = {
            "businessMinutes.export.header.index",
            "businessMinutes.export.header.docNo",
            "businessMinutes.export.header.docType",
            "businessMinutes.export.header.planYear",
            "businessMinutes.export.header.abstract",
            "businessMinutes.export.header.createdAt",
            "businessMinutes.export.header.status",
    };

    /** Độ rộng cột theo ký tự — cố định, không dùng autoSizeColumn (cần font hệ thống, chậm với nhiều dòng). */
    private static final int[] COLUMN_WIDTHS = {6, 24, 34, 10, 60, 14, 16};

    /** Số dòng gần nhất SXSSF còn giữ trong bộ nhớ; dòng cũ hơn đã nằm trên file tạm. */
    private static final int ROW_ACCESS_WINDOW = 100;

    /** Lưới hiện "—" cho ô trống ở cột Số chứng từ / Ngày lập / Trạng thái. */
    private static final String EMPTY_MARK = "—";

    /** Mã trạng thái duyệt có nhãn riêng: khoá message là {@code businessMinutes.export.status.<mã>}. */
    private static final Set<String> KNOWN_APPROVAL_STATUSES = Set.of(
            AppConstants.ApprovalStatus.DRAFT,
            AppConstants.ApprovalStatus.PENDING,
            AppConstants.ApprovalStatus.APPROVED,
            AppConstants.ApprovalStatus.REJECTED,
            AppConstants.ApprovalStatus.CANCELLED);

    /** Số nguyên: nghìn cách nhau dấu phân cách; số thập phân giữ tối đa 6 chữ số lẻ để không làm tròn mất dữ liệu khi hiển thị. */
    private static final String INTEGER_FORMAT = "#,##0";
    private static final String DECIMAL_FORMAT = "#,##0.######";
    /** Cột {@link ExportColumn#plain()}: số nguyên không nghìn (năm "2026", ID); số lẻ vẫn giữ tối đa 6 chữ số lẻ. */
    private static final String PLAIN_INTEGER_FORMAT = "0";
    private static final String PLAIN_DECIMAL_FORMAT = "0.######";
    /** Ô số của Excel chỉ chính xác tới 15 chữ số có nghĩa; dài hơn thì giữ dạng chữ để không sai số. */
    private static final int EXCEL_MAX_PRECISION = 15;

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MessageHelper messageHelper;

    /**
     * Mở một lần xuất.
     *
     * @param docTypeNameOf mã loại chứng từ → tên hiển thị; trả {@code null} thì in nguyên mã
     */
    public Export start(UnaryOperator<String> docTypeNameOf) {
        return start(docTypeNameOf, List.of());
    }

    public Export start(UnaryOperator<String> docTypeNameOf, List<ExportColumn> columns) {
        return start(docTypeNameOf, columns, (key, raw, attrs) -> raw);
    }

    /** @param labeler cột cấu hình lưu mã (ô chọn) ⇒ in nhãn như lưới danh sách, vd Loại lương thực "GAO" → "Gạo" */
    public Export start(UnaryOperator<String> docTypeNameOf, List<ExportColumn> columns, ValueLabeler labeler) {
        return new Export(docTypeNameOf, messageHelper, columns, labeler);
    }

    /** Một file Excel đang ghi dở. Dùng try-with-resources: {@link #close()} xóa file tạm của SXSSF. */
    public static final class Export implements AutoCloseable {

        private final MessageHelper messageHelper;

        private final SXSSFWorkbook workbook = new SXSSFWorkbook(ROW_ACCESS_WINDOW);
        private final Sheet sheet;
        private final UnaryOperator<String> docTypeNameOf;
        private final List<ExportColumn> columns;
        private final ValueLabeler labeler;
        /** Kiểu ô số tạo khi cần (theo định dạng): file không có cột số thì không phát sinh style nào, đầu ra như cũ. */
        private final Map<String, CellStyle> numberStyles = new java.util.HashMap<>();
        private int nextRowIndex = 1;

        private Export(UnaryOperator<String> docTypeNameOf, MessageHelper messageHelper, List<ExportColumn> columns,
                       ValueLabeler labeler) {
            this.docTypeNameOf = docTypeNameOf;
            this.labeler = labeler;
            this.messageHelper = messageHelper;
            this.columns = List.copyOf(columns);
            workbook.setCompressTempFiles(true);
            this.sheet = workbook.createSheet(messageHelper.getMessage("businessMinutes.export.sheetName"));
            writeHeader();
            for (int i = 0; i < (columns.isEmpty() ? COLUMN_WIDTHS.length : columns.size() + 1); i++) {
                int width;
                if (columns.isEmpty()) {
                    width = COLUMN_WIDTHS[i];
                } else {
                    width = i == 0 ? 6 : columns.get(i - 1).width();
                }
                sheet.setColumnWidth(i, Math.clamp(width, 6, 100) * 256);
            }
        }

        /** Ghi nối tiếp một lô dòng, STT đếm tiếp từ lô trước. */
        public void append(List<DocHeaderDto> rows) {
            for (DocHeaderDto dto : rows) {
                Row row = sheet.createRow(nextRowIndex);
                row.createCell(0).setCellValue(nextRowIndex);
                if (!columns.isEmpty()) {
                    for (int i = 0; i < columns.size(); i++) {
                        writeConfiguredCell(row.createCell(i + 1), dto, columns.get(i));
                    }
                    nextRowIndex++;
                    continue;
                }
                row.createCell(1).setCellValue(orEmptyMark(dto.getDocNo()));
                row.createCell(2).setCellValue(docTypeLabelOf(dto.getDocTypeCode()));
                Cell planYear = row.createCell(3);
                if (dto.getPlanYear() != null) {
                    planYear.setCellValue(dto.getPlanYear());
                }
                row.createCell(4).setCellValue(nullToEmpty(dto.getAbstractText()));
                row.createCell(5).setCellValue(dto.getCreatedAt() == null ? EMPTY_MARK : dto.getCreatedAt().format(DATE_FORMATTER));
                row.createCell(6).setCellValue(documentStatus(dto));
                nextRowIndex++;
            }
        }

        /** Hoàn tất và trả nội dung file .xlsx. */
        public byte[] finish() {
            try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                workbook.write(out);
                return out.toByteArray();
            } catch (IOException e) {
                log.error("Lỗi xuất file danh sách biên bản: {}", e.getMessage(), e);
                throw new IllegalStateException(messageHelper.getMessage("businessMinutes.export.error"), e);
            }
        }

        /** `SXSSFWorkbook.close()` tự xóa file tạm (POI 5.4: `dispose()` đã deprecated và được `close()` gọi sẵn). */
        @Override
        public void close() {
            try {
                workbook.close();
            } catch (IOException e) {
                log.warn("Không đóng được workbook xuất danh sách biên bản: {}", e.getMessage());
            }
        }

        private void writeHeader() {
            CellStyle style = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            style.setFont(font);

            Row header = sheet.createRow(0);
            List<String> labels = new ArrayList<>();
            if (columns.isEmpty()) {
                for (String key : HEADER_KEYS) labels.add(messageHelper.getMessage(key));
            } else {
                labels.add(messageHelper.getMessage(HEADER_KEYS[0]));
                columns.forEach(column -> labels.add(column.label()));
            }
            for (int i = 0; i < labels.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(labels.get(i));
                cell.setCellStyle(style);
            }
        }

        private String documentStatus(DocHeaderDto dto) {
            return dto.getExecutionStatus() == null ? statusLabelOf(dto.getApprovalStatus())
                    : messageHelper.getMessage("executionStatus." + dto.getExecutionStatus());
        }

        private CellStyle numberStyle(String format) {
            return numberStyles.computeIfAbsent(format, f -> {
                CellStyle style = workbook.createCellStyle();
                style.setDataFormat(workbook.createDataFormat().getFormat(f));
                return style;
            });
        }

        /** Cột NUMBER có giá trị đọc được là số ⇒ ô số có định dạng; còn lại (trống "—", chữ, số quá dài) ghi chữ như cũ. */
        private void writeConfiguredCell(Cell cell, DocHeaderDto dto, ExportColumn column) {
            String text = configuredValue(dto, column.fieldKey());
            BigDecimal number = column.numeric() ? parseNumber(text) : null;
            if (number == null) {
                cell.setCellValue(text);
                return;
            }
            cell.setCellValue(number.doubleValue());
            boolean integral = number.stripTrailingZeros().scale() <= 0;
            String plainFormat = integral ? PLAIN_INTEGER_FORMAT : PLAIN_DECIMAL_FORMAT;
            String groupedFormat = integral ? INTEGER_FORMAT : DECIMAL_FORMAT;
            cell.setCellStyle(numberStyle(column.plain() ? plainFormat : groupedFormat));
        }

        private static BigDecimal parseNumber(String text) {
            if (text == null || text.isBlank()) {
                return null;
            }
            try {
                BigDecimal number = new BigDecimal(text.trim());
                return number.precision() > EXCEL_MAX_PRECISION ? null : number;
            } catch (NumberFormatException e) {
                return null;
            }
        }

        /** Cùng thứ tự ưu tiên với listCellDisplay của FE: ATTR trước, rồi thuộc tính đầu phiếu. */
        private String configuredValue(DocHeaderDto dto, String key) {
            if ("$STATUS".equals(key)) return documentStatus(dto);
            Object value = dto.getAttrs() == null ? null : dto.getAttrs().get(key);
            if (value == null) value = headerProperty(dto, key);
            String text = value == null ? "" : value.toString();
            if (!text.isBlank()) {
                boolean fromAttrs = dto.getAttrs() != null && dto.getAttrs().containsKey(key);
                Map<String, String> headerAttrs = dto.getAttrs() == null ? Map.of() : dto.getAttrs();
                String labeled = fromAttrs ? labeler.label(key, text, dto.getAttrs())
                        : labeler.labelHeaderValue(key, text, headerAttrs);
                if (labeled != null && !labeled.isBlank()) text = labeled;
            }
            return orEmptyMark(formatIsoDate(text));
        }

        /** Đọc thuộc tính đầu phiếu theo khoá UPPER_SNAKE (vd DOC_NO → docNo); không có thì null. */
        private static Object headerProperty(DocHeaderDto dto, String key) {
            String[] parts = key.toLowerCase(java.util.Locale.ROOT).split("_");
            StringBuilder property = new StringBuilder(parts[0]);
            for (int i = 1; i < parts.length; i++) {
                if (!parts[i].isEmpty()) {
                    property.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
                }
            }
            var bean = PropertyAccessorFactory.forBeanPropertyAccess(dto);
            return bean.isReadableProperty(property.toString()) ? bean.getPropertyValue(property.toString()) : null;
        }

        private static String formatIsoDate(String text) {
            if (text.matches("\\d{4}-\\d{2}-\\d{2}.*")) {
                try { return LocalDate.parse(text.substring(0, 10)).format(DATE_FORMATTER); }
                catch (java.time.format.DateTimeParseException ignored) { /* Keep legacy raw values. */ }
            }
            return text;
        }

        /** Mã lạ (dữ liệu cũ) thì in nguyên mã thay vì để trống — nhìn file còn biết bản ghi có giá trị. */
        private String statusLabelOf(String code) {
            if (code == null || code.isBlank()) {
                return EMPTY_MARK;
            }
            return KNOWN_APPROVAL_STATUSES.contains(code)
                    ? messageHelper.getMessage("businessMinutes.export.status." + code)
                    : code;
        }

        /** Không có tên trong danh mục thì in nguyên mã — nhìn file còn biết chứng từ thuộc loại nào. */
        private String docTypeLabelOf(String docTypeCode) {
            if (docTypeCode == null) {
                return "";
            }
            String name = docTypeNameOf.apply(docTypeCode);
            return name == null || name.isBlank() ? docTypeCode : name;
        }

        private static String orEmptyMark(String value) {
            return value == null || value.isBlank() ? EMPTY_MARK : value;
        }

        private static String nullToEmpty(String value) {
            return value == null ? "" : value;
        }
    }
}
