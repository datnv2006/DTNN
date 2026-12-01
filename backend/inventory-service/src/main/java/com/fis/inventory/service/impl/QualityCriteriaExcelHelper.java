package com.fis.inventory.service.impl;

import com.fis.inventory.constants.QualityApplyScope;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import jakarta.validation.ValidationException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Đọc/ghi file Excel cho 2 màn "Chỉ tiêu chất lượng" và "Chỉ tiêu kho".
 *
 * <p>Tách khỏi {@code QualityCriteriaServiceImpl} vì đây là chuyện ĐỊNH DẠNG FILE, không phải
 * nghiệp vụ: đổi thứ tự cột hay thêm cột không nên phải mở file nghiệp vụ ra đọc.</p>
 *
 * <p>Bộ cột của file NHẬP và file XUẤT trùng nhau ở phần đầu (khác ở chỗ file xuất có thêm Người cập
 * nhật và Trạng thái — hai cột hệ thống tự sinh). Nhờ vậy file vừa xuất ra sửa lại là nhập ngược vào
 * được ngay, không phải dựng lại từ file mẫu.</p>
 *
 * <p>File của màn Chỉ tiêu kho chèn thêm cột "Hình thức bảo quản" ngay sau "Tên hàng hóa" — đúng
 * {@code importableFields()} / {@code exportList()} của prototype Danh-muc-chi-tieu-kho; nhiều giá trị
 * trong một ô ngăn bằng dấu chấm phẩy.</p>
 */
@Slf4j
@Component
public class QualityCriteriaExcelHelper {
    private static final String IMPORT_CODE = QualityApplyScope.IMPORT;
    private static final String EXPORT_CODE = QualityApplyScope.EXPORT;


    /** Ngày trong file theo đúng định dạng người dùng nhìn thấy trên màn hình. */
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Cột chỉ có ở file của màn Chỉ tiêu kho. */
    private static final String PRESERVATION_METHODS_HEADER = "Hình thức bảo quản";
    /** Vị trí cột Hình thức bảo quản ở file màn kho — mọi cột phía sau lùi sang phải một ô. */
    private static final int PRESERVATION_METHODS_COLUMN = 4;
    /** Ngăn nhiều hình thức bảo quản trong một ô (prototype tách bằng {@code split(';')}). */
    private static final String METHOD_SEPARATOR = ";";

    /**
     * Mã hình thức bảo quản (lưu DB) -> nhãn người dùng thấy. PHẢI khớp
     * {@code QUALITY_PRESERVATION_METHOD_OPTIONS} ở FE ({@code quality-criteria.const.ts}).
     *
     * <p>File Excel là thứ người dùng đọc và gõ tay: xuất ra mã ("DongBao") thì khó hiểu, còn nhập
     * nhãn mà lưu nguyên nhãn thì DB lẫn mã với nhãn — lọc/đối chiếu về sau không khớp.</p>
     *
     * <p>Giá trị KHÔNG có trong bảng là lỗi của dòng (sửa 23/09 theo tester): trước đây giữ nguyên
     * giá trị lạ, nên gõ "x" hay "đại đại đi" vào ô Hình thức bảo quản vẫn nhập được và hiện nguyên
     * xi lên lưới — trong khi form thêm tay chỉ cho chọn 5 giá trị này.</p>
     */
    private static final Map<String, String> METHOD_LABELS = new LinkedHashMap<>();

    /**
     * 5 mã của bản cũ (trước md 12/10). KHÔNG còn cho chọn mới nhưng vẫn nhận và vẫn hiện nhãn: bộ đã lưu mang các mã
     * này, bỏ đi thì sửa bộ cũ vỡ validate còn lưới thì hiện mã thô.
     */
    private static final Map<String, String> LEGACY_METHOD_LABELS = new LinkedHashMap<>();

    static {
        // 7 giá trị cố định của md Danh-muc-chi-tieu-kho.md (12/10), đúng thứ tự md.
        METHOD_LABELS.put("KinNapN2", "Bảo quản kín, nạp khí N₂");
        METHOD_LABELS.put("ApSuatThap", "Bảo quản trong điều kiện áp suất thấp");
        METHOD_LABELS.put("ThongGioTuNhien", "Bảo quản thông gió tự nhiên");
        METHOD_LABELS.put("HutAmCoHoc", "Bảo quản hút ẩm cơ học");
        METHOD_LABELS.put("BaoQuanLanh", "Bảo quản lạnh");
        METHOD_LABELS.put("KhoKhoThoang", "Kho khô thoáng, kê cách ẩm");
        METHOD_LABELS.put("BaoThungChongGi", "Đóng bao/thùng, phủ chống gỉ");

        LEGACY_METHOD_LABELS.put("DoRoi", "Đổ rời");
        LEGACY_METHOD_LABELS.put("DongBao", "Đóng bao");
        LEGACY_METHOD_LABELS.put("KinBoSung", "Kín bổ sung khí N2");
        LEGACY_METHOD_LABELS.put("Thoang", "Thoáng tự nhiên");
        LEGACY_METHOD_LABELS.put("LanhKho", "Lạnh khô");
    }

    /** Mã hình thức bảo quản có hợp lệ không — dùng chung cho file nhập và API thêm/sửa (7 mã mới + 5 mã cũ). */
    static boolean isKnownMethod(String code) {
        return code != null && (METHOD_LABELS.containsKey(code) || LEGACY_METHOD_LABELS.containsKey(code));
    }

    /** Nhãn của một mã (mới hoặc cũ); mã lạ trả lại nguyên mã. */
    static String methodLabel(String code) {
        return METHOD_LABELS.getOrDefault(code, LEGACY_METHOD_LABELS.getOrDefault(code, code));
    }

    /** "Bảo quản kín, nạp khí N₂; …" — liệt kê 7 giá trị được chọn trong thông báo lỗi để người nhập biết được gõ gì. */
    static String allowedMethodLabels() {
        return String.join(METHOD_SEPARATOR + " ", METHOD_LABELS.values());
    }

    /** 8 cột nhập được của màn Chỉ tiêu chất lượng — thứ tự quyết định cả file mẫu lẫn cách đọc. */
    static final String[] IMPORT_HEADERS = {
            "Mã bộ chỉ tiêu",
            "Tên bộ chỉ tiêu",
            "Loại hàng",
            "Tên hàng hóa",
            "Điều kiện áp dụng",
            "Ngày hiệu lực",
            "Ngày hết hiệu lực",
            "Văn bản pháp lý",
    };

    /** Hai cột chỉ đọc nối vào cuối file xuất. */
    private static final String[] EXPORT_EXTRA_HEADERS = {"Người cập nhật", "Trạng thái"};

    /** Tiêu đề (đã chuẩn hóa) của hai cột chỉ có ở file xuất — file nhập chấp nhận và bỏ qua, xem {@link #locateColumns}. */
    private static final Set<String> EXPORT_ONLY_HEADERS = Set.of("người cập nhật", "trạng thái");

    /** Thông báo kiểm tra file nhập — nguyên văn md 12/10 và 21/10. */
    static final String NO_DATA_MESSAGE = "File không có dữ liệu";
    static final String INVALID_FORMAT_MESSAGE = "File chưa đúng định dạng";

    /** Một dòng dữ liệu thô đọc từ file, chưa đối chiếu danh mục. */
    public record ImportRow(
            int lineNumber,
            String criteriaCode,
            String criteriaSetName,
            String goodsCategoryName,
            String goodsName,
            /** Chỉ file màn Chỉ tiêu kho có; rỗng = ô trống hoặc file màn Chỉ tiêu chất lượng. */
            List<String> preservationMethods,
            String applyScope,
            LocalDate effectiveDate,
            LocalDate expiryDate,
            String legalDoc,
            /** Lý do dòng không đọc được (ngày sai định dạng…); rỗng = đọc tốt. */
            String readError) {
    }

    /** File mẫu: đúng một dòng tiêu đề. */
    public byte[] buildTemplate(boolean warehouseScope) {
        String[] headers = importHeaders(warehouseScope);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Mau");
            writeHeader(workbook, sheet, headers);
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi tạo file mẫu bộ chỉ tiêu: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể tạo file mẫu: " + e.getMessage(), e);
        }
    }

    /**
     * Xuất danh sách đang lọc; `goodsCategoryName`/`goodsName` (và `preservationMethods` với màn kho)
     * phải được service tra sẵn.
     */
    public byte[] export(List<QualityCriteriaSetDto> rows, boolean warehouseScope) {
        String[] headers = exportHeaders(warehouseScope);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(warehouseScope ? "ChiTieuKho" : "ChiTieuCL");
            writeHeader(workbook, sheet, headers);

            int rowIndex = 1;
            for (QualityCriteriaSetDto dto : rows) {
                List<String> values = exportValues(dto, warehouseScope, headers.length);

                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < values.size(); i++) {
                    row.createCell(i).setCellValue(values.get(i));
                }
            }
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            log.error("Lỗi xuất file bộ chỉ tiêu: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel: " + e.getMessage(), e);
        }
    }

    /** Giá trị các ô của MỘT dòng xuất, đúng thứ tự cột của {@link #exportHeaders}. */
    private List<String> exportValues(QualityCriteriaSetDto dto, boolean warehouseScope, int columnCount) {
        List<String> values = new ArrayList<>(columnCount);
        // "Mã bộ chỉ tiêu" hiển thị là MÃ HÀNG DTQG ở cả hai màn (md 12/10 và 21/10); bộ cũ chưa gắn hàng xuất mã nội bộ.
        values.add(nullToEmpty(dto.getGoodsCode() != null && !dto.getGoodsCode().isBlank()
                ? dto.getGoodsCode() : dto.getCriteriaCode()));
        values.add(nullToEmpty(dto.getCriteriaSetName()));
        values.add(nullToEmpty(dto.getGoodsCategoryName()));
        values.add(nullToEmpty(dto.getGoodsName()));
        if (warehouseScope) {
            values.add(dto.getPreservationMethods() == null
                    ? ""
                    : String.join(METHOD_SEPARATOR + " ", dto.getPreservationMethods().stream()
                            .map(QualityCriteriaExcelHelper::methodLabel)
                            .toList()));
        }
        values.add(applyScopeLabel(dto.getApplyScope()));
        values.add(formatDate(dto.getEffectiveDate()));
        values.add(formatDate(dto.getExpiryDate()));
        values.add(nullToEmpty(dto.getLegalDoc()));
        values.add(nullToEmpty(dto.getUpdatedBy() != null ? dto.getUpdatedBy() : dto.getCreatedBy()));
        values.add(dto.getStatus() != null && dto.getStatus() == 1 ? "Hiệu lực" : "Hết hiệu lực");
        return values;
    }

    /**
     * Đọc file người dùng gửi lên (md 12/10 và 21/10, mục "Nhập từ file").
     *
     * <p>Kiểm TRƯỚC khi đọc dữ liệu, theo đúng thứ tự md: file không có dòng dữ liệu thì báo "File không có dữ liệu";
     * dòng tiêu đề thiếu cột bắt buộc hoặc có cột ngoài mẫu thì báo "File chưa đúng định dạng" kèm "Thiếu cột bắt buộc:
     * …" / "Cột không hợp lệ: …". Cả hai đều là {@link ValidationException} (400) và không nhập dòng nào. Lỗi đọc file
     * (không phải Excel, hỏng…) vẫn là "Không đọc được file: …".</p>
     *
     * <p>Cột được định vị theo TIÊU ĐỀ (không theo vị trí) vì cột không bắt buộc được phép vắng mặt — bỏ cột "Tên hàng
     * hóa" thì mọi cột sau lệch chỗ. So tiêu đề không phân biệt hoa thường/khoảng trắng thừa/dạng mã hóa Unicode.</p>
     */
    public List<ImportRow> read(MultipartFile file, boolean warehouseScope) {
        List<ImportRow> rows = new ArrayList<>();
        try (InputStream is = file.getInputStream();
                Workbook workbook = isCsv(file) ? csvToWorkbook(is) : WorkbookFactory.create(is)) {
            Sheet sheet = workbook.getSheetAt(0);
            if (!hasDataRows(sheet)) {
                throw new ValidationException(NO_DATA_MESSAGE);
            }
            int[] col = locateColumns(sheet.getRow(0), warehouseScope);
            for (int r = 1; r <= sheet.getLastRowNum(); r++) {
                ImportRow row = readRow(sheet.getRow(r), r + 1, warehouseScope, col);
                if (row != null) {
                    rows.add(row);
                }
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.error("Lỗi đọc file nhập bộ chỉ tiêu: {}", e.getMessage(), e);
            throw new IllegalStateException("Không đọc được file: " + e.getMessage(), e);
        }
        return rows;
    }

    private static boolean isCsv(MultipartFile file) {
        String name = file.getOriginalFilename();
        return name != null && name.trim().toLowerCase(Locale.ROOT).endsWith(".csv");
    }

    /**
     * md: "Nhập từ file" nhận cả .csv. Dựng CSV thành sheet trong bộ nhớ (mọi ô là chuỗi) để đi chung đúng một đường
     * kiểm tiêu đề/đọc dòng với Excel — ngày dạng chuỗi dd/MM/yyyy đã được {@code cellDate} nhận sẵn. Tách/giải mã CSV
     * dùng lại bộ của màn Quản lý chứng thư (RFC 4180, UTF-8 hoặc Windows-1258, tự nhận dấu phân cách).
     */
    private static Workbook csvToWorkbook(InputStream is) throws IOException {
        // Đọc + tách CSV trước khi tạo workbook để lỗi đọc file không làm rò workbook
        List<DocRegisterExcelHelper.CsvRecord> records =
                DocRegisterExcelHelper.parseCsv(DocRegisterExcelHelper.decodeCsv(is.readAllBytes()));
        Workbook workbook = new XSSFWorkbook();
        try {
            Sheet sheet = workbook.createSheet();
            for (int r = 0; r < records.size(); r++) {
                Row row = sheet.createRow(r);
                List<String> cells = records.get(r).cells();
                for (int c = 0; c < cells.size(); c++) {
                    row.createCell(c).setCellValue(cells.get(c));
                }
            }
            return workbook;
        } catch (RuntimeException e) {
            workbook.close();
            throw e;
        }
    }

    /** Có ít nhất một dòng DƯỚI tiêu đề chứa nội dung (ô trống/dòng định dạng thừa của Excel không tính). */
    private boolean hasDataRows(Sheet sheet) {
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            for (int c = 0; c < row.getLastCellNum(); c++) {
                if (!cellText(row.getCell(c)).isBlank()) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Vị trí thật trong file của từng cột logic (theo thứ tự {@link #importHeaders}); {@code -1} = cột không bắt buộc
     * vắng mặt. Ném {@link ValidationException} khi thiếu cột bắt buộc hoặc có cột ngoài mẫu.
     *
     * <p>Hai cột "Người cập nhật", "Trạng thái" của FILE XUẤT được chấp nhận và bỏ qua, để file vừa xuất ra sửa lại nhập
     * ngược được (thiết kế từ đầu của helper này). md nói chặt hơn — mọi cột ngoài mẫu đều "không hợp lệ" — nên chỗ này
     * là điểm cần người dùng chốt.</p>
     */
    private int[] locateColumns(Row headerRow, boolean warehouseScope) {
        String[] expected = importHeaders(warehouseScope);
        int[] col = new int[expected.length];
        Arrays.fill(col, -1);
        List<String> invalid = new ArrayList<>();
        if (headerRow != null) {
            mapHeaderCells(headerRow, expected, col, invalid);
        }
        List<String> missing = new ArrayList<>();
        for (int logical : requiredColumns(warehouseScope)) {
            if (col[logical] < 0) {
                missing.add(expected[logical]);
            }
        }
        if (!missing.isEmpty() || !invalid.isEmpty()) {
            throw new ValidationException(columnErrorMessage(missing, invalid));
        }
        return col;
    }

    /** Gán vị trí thật cho từng cột logic ({@code col}); tiêu đề ngoài mẫu (trừ cột chỉ có ở file xuất) vào {@code invalid}. */
    private void mapHeaderCells(Row headerRow, String[] expected, int[] col, List<String> invalid) {
        for (int c = 0; c < headerRow.getLastCellNum(); c++) {
            String raw = cellText(headerRow.getCell(c));
            if (raw.isBlank()) {
                continue;
            }
            String key = normalizeHeader(raw);
            int logical = indexOfHeader(expected, key);
            if (logical >= 0 && col[logical] < 0) {
                col[logical] = c;
            } else if (logical < 0 && !EXPORT_ONLY_HEADERS.contains(key)) {
                invalid.add(raw);
            }
        }
    }

    private static String columnErrorMessage(List<String> missing, List<String> invalid) {
        StringBuilder message = new StringBuilder(INVALID_FORMAT_MESSAGE);
        if (!missing.isEmpty()) {
            message.append(". Thiếu cột bắt buộc: ").append(String.join(", ", missing));
        }
        if (!invalid.isEmpty()) {
            message.append(". Cột không hợp lệ: ").append(String.join(", ", invalid));
        }
        return message.toString();
    }

    /**
     * Chỉ số (trong thứ tự cột logic) của các cột BẮT BUỘC: Mã bộ chỉ tiêu, Tên bộ chỉ tiêu, Loại hàng, Điều kiện áp dụng,
     * Ngày hiệu lực. Không bắt buộc: Tên hàng hóa, Hình thức bảo quản (màn kho), Ngày hết hiệu lực, Văn bản pháp lý.
     */
    private static int[] requiredColumns(boolean warehouseScope) {
        int shift = warehouseScope ? 1 : 0;
        return new int[] {0, 1, 2, 4 + shift, 5 + shift};
    }

    private static int indexOfHeader(String[] expected, String normalizedKey) {
        for (int i = 0; i < expected.length; i++) {
            if (normalizeHeader(expected[i]).equals(normalizedKey)) {
                return i;
            }
        }
        return -1;
    }

    /** NFC + bỏ khoảng trắng thừa + không phân biệt hoa thường — "Mã  bộ chỉ tiêu " khớp "mã bộ chỉ tiêu". */
    private static String normalizeHeader(String value) {
        return Normalizer.normalize(value, Normalizer.Form.NFC).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    /** Ô tại vị trí {@code index} của dòng; {@code -1} (cột vắng mặt) hoặc ô không có thì {@code null}. */
    private static Cell cellAt(Row row, int index) {
        return index < 0 ? null : row.getCell(index);
    }

    private ImportRow readRow(Row row, int lineNumber, boolean warehouseScope, int[] col) {
        if (row == null) {
            return null;
        }
        // File màn kho có thêm cột Hình thức bảo quản ở vị trí 4 nên các cột sau lệch 1 ô.
        int shift = warehouseScope ? 1 : 0;
        String code = cellText(cellAt(row, col[0]));
        String name = cellText(cellAt(row, col[1]));
        String categoryName = cellText(cellAt(row, col[2]));
        String goodsName = cellText(cellAt(row, col[3]));
        List<String> methods = warehouseScope
                ? parseMethods(cellText(cellAt(row, col[PRESERVATION_METHODS_COLUMN])))
                : List.of();
        String applyScope = parseApplyScope(cellText(cellAt(row, col[4 + shift])));
        String legalDoc = cellText(cellAt(row, col[7 + shift]));

        // Dòng trống hoàn toàn (Excel hay để lại) — bỏ qua, không tính là lỗi.
        if (code.isBlank() && name.isBlank() && categoryName.isBlank()) {
            return null;
        }

        String readError = unknownMethodsError(methods);
        LocalDate effectiveDate = null;
        LocalDate expiryDate = null;
        try {
            effectiveDate = cellDate(cellAt(row, col[5 + shift]));
            expiryDate = cellDate(cellAt(row, col[6 + shift]));
        } catch (DateTimeParseException e) {
            readError = "Ngày hiệu lực / Ngày hết hiệu lực không đúng định dạng dd/MM/yyyy";
        }

        return new ImportRow(lineNumber, code, name, categoryName, goodsName, methods, applyScope,
                effectiveDate, expiryDate, legalDoc, readError);
    }

    private static String[] importHeaders(boolean warehouseScope) {
        if (!warehouseScope) {
            return IMPORT_HEADERS;
        }
        List<String> headers = new ArrayList<>(Arrays.asList(IMPORT_HEADERS));
        headers.add(PRESERVATION_METHODS_COLUMN, PRESERVATION_METHODS_HEADER);
        return headers.toArray(String[]::new);
    }

    private static String[] exportHeaders(boolean warehouseScope) {
        List<String> headers = new ArrayList<>(Arrays.asList(importHeaders(warehouseScope)));
        headers.addAll(Arrays.asList(EXPORT_EXTRA_HEADERS));
        return headers.toArray(String[]::new);
    }

    private void writeHeader(Workbook workbook, Sheet sheet, String[] headers) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);

        Row header = sheet.createRow(0);
        for (int i = 0; i < headers.length; i++) {
            Cell cell = header.createCell(i);
            cell.setCellValue(headers[i]);
            cell.setCellStyle(style);
        }
    }

    /**
     * "Đổ rời; DongBao;; X" -> [DoRoi, DongBao, X]: bỏ phần tử trống, nhận cả nhãn lẫn mã (file vừa
     * xuất ra nhập ngược lại được) và quy về MÃ để khớp dữ liệu lưu từ form.
     */
    private List<String> parseMethods(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        return Arrays.stream(raw.split(METHOD_SEPARATOR))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(this::toMethodCode)
                .toList();
    }

    /** Rỗng nếu mọi hình thức đều có trong danh mục; ngược lại là câu lỗi nêu đúng giá trị sai. */
    private String unknownMethodsError(List<String> methods) {
        List<String> unknown = methods.stream().filter(code -> !isKnownMethod(code)).distinct().toList();
        if (unknown.isEmpty()) {
            return "";
        }
        return "Hình thức bảo quản không có trong danh mục: \""
                + String.join("\", \"", unknown) + "\". Chỉ nhận: " + allowedMethodLabels();
    }

    private String toMethodCode(String value) {
        for (Map<String, String> catalog : List.of(METHOD_LABELS, LEGACY_METHOD_LABELS)) {
            for (Map.Entry<String, String> entry : catalog.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(value) || entry.getValue().equalsIgnoreCase(value)) {
                    return entry.getKey();
                }
            }
        }
        return value;
    }

    /** Nhận cả nhãn tiếng Việt lẫn mã gốc để file xuất ra nhập ngược lại được. */
    private String parseApplyScope(String raw) {
        String value = raw == null ? "" : raw.trim();
        // File xuất bản cũ ghi mã NhapHang/XuatHang → vẫn nhập lại được; luôn trả mã mới (APPLY_COND: 0/1).
        if (value.equalsIgnoreCase("Nhập hàng") || IMPORT_CODE.equals(QualityApplyScope.normalize(value))) {
            return IMPORT_CODE;
        }
        if (value.equalsIgnoreCase("Xuất hàng") || EXPORT_CODE.equals(QualityApplyScope.normalize(value))) {
            return EXPORT_CODE;
        }
        return "";
    }

    private String applyScopeLabel(String applyScope) {
        String code = QualityApplyScope.normalize(applyScope);
        if (IMPORT_CODE.equals(code)) {
            return "Nhập hàng";
        }
        return EXPORT_CODE.equals(code) ? "Xuất hàng" : "";
    }

    private String formatDate(LocalDate date) {
        return date == null ? "" : date.format(DATE_FORMAT);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String cellText(Cell cell) {
        if (cell == null) {
            return "";
        }
        return switch (cell.getCellType()) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getLocalDateTimeCellValue().toLocalDate().format(DATE_FORMAT)
                    // Mã bộ chỉ tiêu toàn số sẽ ra "12345.0" nếu để mặc định — cắt phần thập phân.
                    : String.valueOf((long) cell.getNumericCellValue());
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            case FORMULA -> cell.getCellFormula();
            default -> "";
        };
    }

    /**
     * Ô ngày: nhận cả ô định dạng Date của Excel lẫn chuỗi dd/MM/yyyy người dùng gõ tay.
     *
     * @throws DateTimeParseException khi ô có nội dung nhưng không parse được — để nơi gọi báo đúng
     *         dòng lỗi thay vì âm thầm ghi null vào cột bắt buộc.
     */
    private LocalDate cellDate(Cell cell) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return null;
        }
        if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate();
        }
        String text = cellText(cell);
        return text.isBlank() ? null : LocalDate.parse(text, DATE_FORMAT);
    }
}
