package com.fis.category.util;

import com.business.common.util.VietnameseText;
import com.fis.category.dto.InspectionOrgDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Excel cho Tổ chức đánh giá sự phù hợp: file mẫu, xuất danh sách, đọc file import + ghi cột log.
 *
 * <p>Nhãn cột là TIẾNG VIỆT cố định (file Excel là sản phẩm hướng người dùng Việt, không đổi theo locale);
 * thông báo lỗi mới đi qua {@link MessageHelper}. Cột import khớp theo nhãn hoặc tên property (không phân biệt
 * dấu, hoa/thường, bỏ dấu * bắt buộc) nên thứ tự cột trong file không quan trọng.</p>
 */
@Component
@RequiredArgsConstructor
public class InspectionOrgExcelHelper {

    private static final DateTimeFormatter OUT_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<DateTimeFormatter> IN_DATES = List.of(
            DateTimeFormatter.ofPattern("dd/MM/uuuu"),
            DateTimeFormatter.ofPattern("d/M/uuuu"),
            DateTimeFormatter.ISO_LOCAL_DATE);

    /** Nền xanh của dòng tiêu đề file xuất (cùng màu các file xuất khác trong service). */
    private static final byte[] HEADER_BG_RGB = new byte[]{(byte) 0x1F, (byte) 0x4E, (byte) 0x79};

    private final MessageHelper messageHelper;

    /** Cột của file import/export: tên property (alias), nhãn tiếng Việt, bắt buộc hay không. */
    public enum Col {
        TAX_CODE("taxCode", "Mã tổ chức (MST)", true),
        NAME("name", "Tên tổ chức", true),
        SHORT_NAME("shortName", "Tên viết tắt", false),
        ORG_TYPE("orgTypes", "Loại tổ chức", true),
        ORG_TYPE_OTHER("orgTypeOther", "Loại tổ chức (khác)", false),
        REPRESENTATIVE("representative", "Người đại diện", true),
        REPRESENTATIVE_ID_NO("representativeIdNo", "Số CCCD người đại diện", true),
        PROVINCE("province", "Tỉnh/Thành phố", true),
        WARD("ward", "Phường/Xã", true),
        ADDRESS("address", "Địa chỉ chi tiết", true),
        PHONE("phone", "Số điện thoại", true),
        EMAIL("email", "Email", false),
        WEBSITE("website", "Website", false),
        REGISTRATION_NO("registrationNo", "Số văn bản/Số GCN đăng ký hoạt động", true),
        EFFECTIVE_DATE("registrationEffectiveDate", "Ngày hiệu lực", true),
        EXPIRY_DATE("registrationExpiryDate", "Ngày hết hiệu lực", false),
        FOUNDED_DATE("foundedDate", "Ngày thành lập", true),
        NOTE("note", "Ghi chú", false),
        STATUS("status", "Trạng thái", false);

        final String key;
        public final String label;
        final boolean required;

        Col(String key, String label, boolean required) {
            this.key = key;
            this.label = label;
            this.required = required;
        }

        boolean isDate() {
            return this == EFFECTIVE_DATE || this == EXPIRY_DATE || this == FOUNDED_DATE;
        }
    }

    /** Một dòng dữ liệu đã đọc từ file: DTO chưa có orgTypes (service tra danh mục), lỗi cú pháp đã gom sẵn. */
    public record ImportRow(int rowNum, InspectionOrgDto dto, List<String> rawOrgTypes, Integer status,
                            List<String> errors) {
    }

    // ───────────────────────────── mẫu / xuất ─────────────────────────────

    public byte[] buildTemplate() throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Mau");
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);

            Row header = sheet.createRow(0);
            for (Col c : Col.values()) {
                Cell cell = header.createCell(c.ordinal());
                cell.setCellValue(c.label);
                cell.setCellStyle(headerStyle);
                sheet.autoSizeColumn(c.ordinal());
            }
            return toBytes(workbook);
        }
    }

    /**
     * Xuất danh sách. Thứ tự cột bám màn danh sách: các cột nhập liệu, rồi Ngày cập nhật · Người cập nhật · Trạng thái.
     *
     * @param orgTypeLabels mã loại tổ chức -> tên hiển thị (AP_DOMAIN ORGANIZATION_TYPE); thiếu thì in mã
     */
    public byte[] buildExport(List<InspectionOrgDto> list, Map<String, String> orgTypeLabels) throws IOException {
        List<String> headers = new ArrayList<>();
        for (Col c : Col.values()) {
            if (c != Col.STATUS) {
                headers.add(c.label);
            }
        }
        headers.add("Ngày cập nhật");
        headers.add("Người cập nhật");
        headers.add(Col.STATUS.label);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("ToChucDanhGiaSuPhuHop");
            CellStyle headerStyle = exportHeaderStyle(workbook);
            Row header = sheet.createRow(0);
            header.setHeightInPoints(22f);
            for (int i = 0; i < headers.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers.get(i));
                cell.setCellStyle(headerStyle);
            }

            int r = 1;
            for (InspectionOrgDto d : list) {
                writeExportRow(sheet.createRow(r++), d, orgTypeLabels);
            }
            for (int i = 0; i < headers.size(); i++) {
                sheet.autoSizeColumn(i);
            }
            return toBytes(workbook);
        }
    }

    private void writeExportRow(Row row, InspectionOrgDto d, Map<String, String> orgTypeLabels) {
        int i = 0;
        row.createCell(i++).setCellValue(nz(d.getTaxCode()));
        row.createCell(i++).setCellValue(nz(d.getName()));
        row.createCell(i++).setCellValue(nz(d.getShortName()));
        row.createCell(i++).setCellValue(joinOrgTypes(d.getOrgTypes(), orgTypeLabels));
        row.createCell(i++).setCellValue(nz(d.getOrgTypeOther()));
        row.createCell(i++).setCellValue(nz(d.getRepresentative()));
        row.createCell(i++).setCellValue(nz(d.getRepresentativeIdNo()));
        row.createCell(i++).setCellValue(nz(d.getProvince()));
        row.createCell(i++).setCellValue(nz(d.getWard()));
        row.createCell(i++).setCellValue(nz(d.getAddress()));
        row.createCell(i++).setCellValue(nz(d.getPhone()));
        row.createCell(i++).setCellValue(nz(d.getEmail()));
        row.createCell(i++).setCellValue(nz(d.getWebsite()));
        row.createCell(i++).setCellValue(nz(d.getRegistrationNo()));
        row.createCell(i++).setCellValue(fmt(d.getRegistrationEffectiveDate()));
        row.createCell(i++).setCellValue(fmt(d.getRegistrationExpiryDate()));
        row.createCell(i++).setCellValue(fmt(d.getFoundedDate()));
        row.createCell(i++).setCellValue(nz(d.getNote()));
        row.createCell(i++).setCellValue(d.getUpdatedAt() != null ? d.getUpdatedAt().toLocalDate().format(OUT_DATE) : "");
        row.createCell(i++).setCellValue(nz(d.getUpdatedBy()));
        row.createCell(i).setCellValue(d.getStatus() != null && d.getStatus() == 1 ? "Hiệu lực" : "Hết hiệu lực");
    }

    /** Loại tổ chức trong file xuất: ĐẦY ĐỦ nhãn, nối "; " (không cắt "; ..." như ô danh sách trên màn hình). */
    private static String joinOrgTypes(List<String> codes, Map<String, String> labels) {
        if (codes == null || codes.isEmpty()) {
            return "";
        }
        return codes.stream().map(c -> labels.getOrDefault(c, c)).collect(Collectors.joining("; "));
    }

    private CellStyle exportHeaderStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        font.setColor(IndexedColors.WHITE.getIndex());
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(HEADER_BG_RGB, null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setAlignment(HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        thinBorders(style);
        return style;
    }

    // ───────────────────────────── import ─────────────────────────────

    /** Mở sheet đầu của workbook: kiểm cấu trúc header, dựng ánh xạ cột và 2 cột log ở cuối. */
    public ImportSheet openForImport(Workbook workbook) {
        Sheet sheet = workbook.getSheetAt(0);
        if (sheet == null) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.noSheet"));
        }
        Row headerRow = sheet.getRow(0);
        if (headerRow == null) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.invalidFormat"));
        }
        ImportSheet is = new ImportSheet(workbook, sheet, headerRow);
        if (sheet.getLastRowNum() < 1) {
            throw new ValidationException(messageHelper.getMessage("inspectionOrg.validation.file.empty"));
        }
        is.prepareLogColumns();
        return is;
    }

    /** Trạng thái đọc/ghi log của một lần import trên một workbook. */
    public final class ImportSheet {
        private final Workbook workbook;
        private final Sheet sheet;
        private final Row headerRow;
        private final DataFormatter formatter = new DataFormatter();
        private final Map<Col, Integer> colIndex = new EnumMap<>(Col.class);
        private int statusCol;
        private int detailCol;
        private CellStyle okStyle;
        private CellStyle okDetailStyle;
        private CellStyle errStyle;
        private CellStyle errDetailStyle;

        private ImportSheet(Workbook workbook, Sheet sheet, Row headerRow) {
            this.workbook = workbook;
            this.sheet = sheet;
            this.headerRow = headerRow;
            mapHeader();
        }

        private void mapHeader() {
            Map<String, Col> byName = new HashMap<>();
            for (Col c : Col.values()) {
                byName.put(normalize(c.label), c);
                byName.put(normalize(c.key), c);
            }
            List<String> unknown = new ArrayList<>();
            for (Cell cell : headerRow) {
                String text = formatter.formatCellValue(cell).trim();
                if (text.isEmpty()) {
                    continue;
                }
                Col col = byName.get(normalize(text));
                if (col == null) {
                    unknown.add(text);
                } else {
                    colIndex.putIfAbsent(col, cell.getColumnIndex());
                }
            }
            List<String> missing = Arrays.stream(Col.values())
                    .filter(c -> c.required && !colIndex.containsKey(c)).map(c -> c.label).toList();
            if (!missing.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage(
                        "inspectionOrg.validation.file.missingRequiredColumns", String.join(", ", missing)));
            }
            if (!unknown.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage(
                        "inspectionOrg.validation.file.invalidColumns", String.join(", ", unknown)));
            }
        }

        private void prepareLogColumns() {
            int last = 0;
            for (Cell cell : headerRow) {
                if (!formatter.formatCellValue(cell).trim().isEmpty()) {
                    last = Math.max(last, cell.getColumnIndex());
                }
            }
            statusCol = last + 1;
            detailCol = last + 2;

            CellStyle head = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            font.setColor(IndexedColors.WHITE.getIndex());
            head.setFont(font);
            head.setFillForegroundColor(IndexedColors.DARK_RED.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            head.setAlignment(HorizontalAlignment.CENTER);
            head.setVerticalAlignment(VerticalAlignment.CENTER);
            thinBorders(head);
            Cell hs = headerRow.createCell(statusCol);
            hs.setCellValue(messageHelper.getMessage("inspectionOrg.import.log.statusHeader"));
            hs.setCellStyle(head);
            Cell hd = headerRow.createCell(detailCol);
            hd.setCellValue(messageHelper.getMessage("inspectionOrg.import.log.detailHeader"));
            hd.setCellStyle(head);

            okStyle = logStyle(IndexedColors.GREEN, true, true, false);
            okDetailStyle = logStyle(IndexedColors.GREY_50_PERCENT, false, false, false);
            errStyle = logStyle(IndexedColors.RED, true, true, false);
            errDetailStyle = logStyle(IndexedColors.RED, false, false, true);
        }

        private CellStyle logStyle(IndexedColors color, boolean bold, boolean centered, boolean wrap) {
            CellStyle style = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setColor(color.getIndex());
            font.setBold(bold);
            style.setFont(font);
            if (centered) {
                style.setAlignment(HorizontalAlignment.CENTER);
            }
            style.setWrapText(wrap);
            style.setVerticalAlignment(VerticalAlignment.CENTER);
            thinBorders(style);
            return style;
        }

        public int lastRowNum() {
            return sheet.getLastRowNum();
        }

        /** Đọc dòng {@code index} (0-based). Trả {@code null} nếu dòng trống hoàn toàn (bỏ qua, không tính). */
        public ImportRow readRow(int index) {
            Row row = sheet.getRow(index);
            if (row == null) {
                return null;
            }
            List<String> errors = new ArrayList<>();
            InspectionOrgDto dto = new InspectionOrgDto();
            boolean any = false;
            for (Map.Entry<Col, Integer> entry : colIndex.entrySet()) {
                Col c = entry.getKey();
                Cell cell = row.getCell(entry.getValue());
                String text = formatter.formatCellValue(cell).trim();
                if (!text.isEmpty()) {
                    any = true;
                }
                if (c.isDate()) {
                    assignDate(dto, c, cell, text, errors);
                } else {
                    assignText(dto, c, text);
                }
            }
            if (!any) {
                return null;
            }
            Integer status = parseStatus(row);
            // Bản ghi chưa có dòng "Loại tổ chức" thô thì rawOrgTypes rỗng — service báo thiếu bắt buộc.
            List<String> rawTypes = splitList(cellText(row, Col.ORG_TYPE));
            return new ImportRow(index + 1, dto, rawTypes, status, errors);
        }

        private String cellText(Row row, Col c) {
            Integer idx = colIndex.get(c);
            return idx == null ? "" : formatter.formatCellValue(row.getCell(idx)).trim();
        }

        /** Cột Trạng thái: có "Hết" -> 0; có giá trị khác -> 1; trống/không có cột -> null (giữ trạng thái cũ). */
        private Integer parseStatus(Row row) {
            String s = cellText(row, Col.STATUS);
            if (s.isEmpty()) {
                return null;
            }
            return VietnameseText.chuanHoa(s).startsWith("HET") ? 0 : 1;
        }

        private void assignText(InspectionOrgDto dto, Col c, String text) {
            String v = text.isEmpty() ? null : text;
            switch (c) {
                case TAX_CODE -> dto.setTaxCode(v);
                case NAME -> dto.setName(v);
                case SHORT_NAME -> dto.setShortName(v);
                case ORG_TYPE_OTHER -> dto.setOrgTypeOther(v);
                case REPRESENTATIVE -> dto.setRepresentative(v);
                case REPRESENTATIVE_ID_NO -> dto.setRepresentativeIdNo(v);
                case PROVINCE -> dto.setProvince(v);
                case WARD -> dto.setWard(v);
                case ADDRESS -> dto.setAddress(v);
                case PHONE -> dto.setPhone(v);
                case EMAIL -> dto.setEmail(v);
                case WEBSITE -> dto.setWebsite(v);
                case REGISTRATION_NO -> dto.setRegistrationNo(v);
                case NOTE -> dto.setNote(v);
                default -> { /* ORG_TYPE và STATUS được xử lý riêng; ngày đi qua assignDate */ }
            }
        }

        private void assignDate(InspectionOrgDto dto, Col c, Cell cell, String text, List<String> errors) {
            if (text.isEmpty()) {
                return;
            }
            LocalDate date = parseDate(cell, text);
            if (date == null) {
                errors.add(messageHelper.getMessage("inspectionOrg.import.invalidDate", c.label));
                return;
            }
            switch (c) {
                case EFFECTIVE_DATE -> dto.setRegistrationEffectiveDate(date);
                case EXPIRY_DATE -> dto.setRegistrationExpiryDate(date);
                default -> dto.setFoundedDate(date);
            }
        }

        /** Ngày trong ô: ô kiểu ngày của Excel, hoặc chuỗi dd/MM/yyyy, d/M/yyyy, yyyy-MM-dd. Không đọc được -> null. */
        private LocalDate parseDate(Cell cell, String text) {
            if (cell != null && cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                return cell.getLocalDateTimeCellValue().toLocalDate();
            }
            for (DateTimeFormatter f : IN_DATES) {
                try {
                    return LocalDate.parse(text, f);
                } catch (DateTimeParseException ignored) {
                    // thử khuôn kế tiếp
                }
            }
            return null;
        }

        public void markSuccess(int rowNum, boolean updated) {
            Row row = sheet.getRow(rowNum - 1);
            Cell s = row.createCell(statusCol);
            s.setCellValue(messageHelper.getMessage("inspectionOrg.import.log.statusSuccess"));
            s.setCellStyle(okStyle);
            Cell d = row.createCell(detailCol);
            d.setCellValue(messageHelper.getMessage(updated
                    ? "inspectionOrg.import.log.successUpdated" : "inspectionOrg.import.log.successCreated"));
            d.setCellStyle(okDetailStyle);
        }

        public void markFailure(int rowNum, String detail) {
            Row row = sheet.getRow(rowNum - 1);
            Cell s = row.createCell(statusCol);
            s.setCellValue(messageHelper.getMessage("inspectionOrg.import.log.statusFailed"));
            s.setCellStyle(errStyle);
            Cell d = row.createCell(detailCol);
            d.setCellValue(detail);
            d.setCellStyle(errDetailStyle);
        }

        /** Ghi workbook (đã có cột log) ra Base64. */
        public String toBase64() throws IOException {
            sheet.autoSizeColumn(statusCol);
            sheet.setColumnWidth(statusCol, Math.max(sheet.getColumnWidth(statusCol), 18 * 256));
            sheet.setColumnWidth(detailCol, 40 * 256);
            return Base64.getEncoder().encodeToString(toBytes(workbook));
        }
    }

    // ───────────────────────────── tiện ích ─────────────────────────────

    /** Tách ô nhiều giá trị theo ; hoặc , — bỏ phần tử rỗng và trùng. */
    private static List<String> splitList(String raw) {
        if (raw == null || raw.isBlank()) {
            return new ArrayList<>();
        }
        return Arrays.stream(raw.split("[,;]")).map(String::trim).filter(s -> !s.isEmpty()).distinct().toList();
    }

    /** Chuẩn hoá để so khớp tên cột: bỏ dấu *, bỏ dấu tiếng Việt, hoa, gộp khoảng trắng. */
    static String normalize(String s) {
        return VietnameseText.chuanHoa(s.replace("*", "")).replaceAll("\\s+", " ").trim();
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static String fmt(LocalDate d) {
        return d == null ? "" : d.format(OUT_DATE);
    }

    private static void thinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }

    private static byte[] toBytes(Workbook workbook) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        workbook.write(out);
        return out.toByteArray();
    }
}
