package com.fis.inventory.service.impl;

import com.fis.inventory.dto.DocRegisterDto;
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
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Ghi/đọc file Excel của màn "Quản lý chứng thư": Xuất danh sách, file mẫu nhập, đọc file nhập.
 *
 * <p>Cột XUẤT bám đúng cột lưới của {@code 6-Quan-ly-chung-thu.md}. Cột NHẬP nhận theo NHÃN trường, không theo thứ tự (md
 * "Nhập từ file": "cột nhận theo nhãn trường"; prototype {@code danh-muc-crud.js validateImportHeaders}): tiêu đề có hoặc
 * không có hậu tố " (*)" đều được, cột đảo chỗ vẫn đọc đúng; thiếu cột bắt buộc hoặc có cột lạ thì từ chối cả file.</p>
 *
 * <p>Tách khỏi service vì đây là chuyện ĐỊNH DẠNG FILE; việc tra tên → khóa và lưu nằm ở {@link DocRegisterServiceImpl}.
 * Đọc file có chặn kích thước (số dòng, độ dài ô) ngay trong lúc đọc để file lớn/độc không làm đầy bộ nhớ trước khi service
 * kịp từ chối.</p>
 */
@Slf4j
@Component
public class DocRegisterExcelHelper {

    /**
     * Một cột của file nhập: nhãn ĐÚNG chữ trường trên form (prototype {@code importColLabel}). Thứ tự khai báo = thứ tự cột
     * của file mẫu, trùng file tham chiếu BA {@code Import-chung-thu-CTGD-Gao-2026.xlsx} (28 cột). {@code required}: cột PHẢI
     * CÓ MẶT trong file (md: "Cột bắt buộc trong file = các trường bắt buộc của form") — KHÔNG kiểm từng ô.
     *
     * <p>Người tạo / Ngày tạo do hệ thống ghi, 2 cột gộp "Thời gian giám định" / "Chỉ tiêu ATTP" chỉ để hiển thị: vẫn là cột
     * hợp lệ của file (file BA có) nhưng khi nhập bị bỏ qua.</p>
     */
    enum ImportColumn {
        CONTRACT_NO("Số hợp đồng", true),
        CONTRACT_SIGN_DATE("Ngày ký hợp đồng", false),
        DOC_TYPE("Loại chứng từ", true),
        DOC_NO("Số chứng thư / Số phiếu", true),
        DOC_DATE("Ngày cấp", true),
        ORG_UNIT("Chi cục DTNN khu vực", false),
        WAREHOUSE("Điểm kho", false),
        GOODS_CATEGORY("Loại hàng", true),
        GOODS("Tên hàng hóa", true),
        QUANTITY("Số lượng hàng giám định (tấn)", false),
        SUPPLIER("Nhà cung cấp", false),
        INSPECTION_ORG("Tổ chức giám định", true),
        TEST_ORG("Tổ chức thử nghiệm", false),
        INSPECTION_PLACE("Địa điểm lấy mẫu/giám định", false),
        PHYS_SAMPLE_DATE("Thời gian giám định — Ngày nhận", false),
        PHYS_RESULT_DATE("Thời gian giám định — Ngày trả", false),
        FOOD_SAFETY_SAMPLE_DATE("Chỉ tiêu ATTP — Ngày nhận", false),
        FOOD_SAFETY_RESULT_DATE("Chỉ tiêu ATTP — Ngày trả", false),
        PHYS_PERIOD("Thời gian giám định", false),
        FOOD_SAFETY_PERIOD("Chỉ tiêu ATTP", false),
        REPORT_DATE("Ngày đơn vị báo cáo", false),
        BID_PACKAGE("Gói thầu", false),
        NOTE("Ghi chú", false),
        DESCRIPTION("Mô tả", false),
        ATTACHMENTS("File tài liệu đính kèm", true),
        CREATED_BY("Người tạo", false),
        CREATED_AT("Ngày tạo", false),
        STATUS("Trạng thái", false);

        private static final Map<String, ImportColumn> BY_KEY = new HashMap<>();

        static {
            for (ImportColumn column : values()) {
                BY_KEY.put(headerKey(column.label), column);
            }
        }

        final String label;
        final boolean required;

        ImportColumn(String label, boolean required) {
            this.label = label;
            this.required = required;
        }

        /** Tiêu đề trong file mẫu: trường bắt buộc thêm " (*)". */
        String templateLabel() {
            return required ? label + REQUIRED_SUFFIX : label;
        }
    }

    /** Hậu tố đánh dấu cột bắt buộc trong file mẫu. */
    private static final String REQUIRED_SUFFIX = " (*)";

    /** Chặn file quá lớn làm treo giao dịch nhập: quá số dòng DỮ LIỆU này thì từ chối cả file (đếm ngay lúc đọc). */
    static final int MAX_IMPORT_ROWS = 5000;

    /** Số dòng vật lý tối đa của một sheet Excel được duyệt (gồm cả dòng trống) — chặn sheet "kéo dài" hàng triệu dòng rỗng. */
    static final int MAX_SHEET_ROWS = 50_000;

    /** Độ dài tối đa của một ô; dài hơn là dữ liệu hỏng/độc, từ chối file (mọi trường của chứng thư đều ngắn hơn nhiều). */
    static final int MAX_CELL_CHARS = 5_000;

    static final String SHEET_NAME = "QuanLyChungThu";

    /** Gạch nối giữa nhãn ("Thời gian giám định — Ngày nhận"): gõ "-", "–" hay "—" đều coi là một. */
    private static final Pattern LABEL_DASH = Pattern.compile(" [-–—] ");

    /** Dấu thứ tự byte (BOM) đầu file UTF-8 — viết bằng mã số để công cụ soạn thảo không làm mất ký tự vô hình. */
    private static final char BOM = (char) 0xFEFF;

    /** Dạng {@code ddd.ddd} (tối đa 3 chữ số nguyên, đúng 3 chữ số thập phân) — dạng DUY NHẤT bộ đọc Số lượng coi là mơ hồ. */
    private static final Pattern THREE_DECIMALS = Pattern.compile("\\d{1,3}\\.\\d{3}");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    /** Một dòng dữ liệu của file nhập: số dòng trong file (tính cả dòng tiêu đề) + chữ của từng cột nhận được. */
    public record ImportRow(int line, Map<ImportColumn, String> cells) {
        /** Chữ của cột {@code column}; file không có cột đó hoặc ô trống trả chuỗi rỗng. */
        public String cell(ImportColumn column) {
            return cells.getOrDefault(column, "");
        }
    }

    /** Một dòng CSV: số dòng vật lý nơi nó bắt đầu (ô trong nháy kép có thể xuống dòng) + các ô. */
    record CsvRecord(int line, List<String> cells) {
        boolean isBlank() {
            return cells.stream().allMatch(String::isBlank);
        }
    }

    /**
     * File nhập không dùng được vì lý do người dùng sửa được (quá lớn/quá nhiều dòng, ô quá dài). Mang KHÓA message để
     * service dựng thông báo tiếng Việt/Anh; helper không giữ {@code MessageHelper}.
     */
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

    /**
     * Dòng tiêu đề thiếu cột bắt buộc và/hoặc có cột lạ — md: "File chưa đúng định dạng" kèm "Thiếu cột bắt buộc: …" /
     * "Cột không hợp lệ: …". Giữ hai danh sách để service ghép câu.
     */
    public static class HeaderException extends ImportException {
        private final transient List<String> missing;
        private final transient List<String> invalid;

        HeaderException(List<String> missing, List<String> invalid) {
            super("docRegister.import.file.wrongFormat");
            this.missing = List.copyOf(missing);
            this.invalid = List.copyOf(invalid);
        }

        public List<String> getMissing() {
            return missing;
        }

        public List<String> getInvalid() {
            return invalid;
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Xuất danh sách / file mẫu
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Xuất danh sách theo mẫu "THỐNG KÊ THÔNG TIN CHI TIẾT VỀ CHỨNG THƯ GIÁM ĐỊNH CHẤT LƯỢNG VÀ PHIẾU AN TOÀN THỰC PHẨM"
     * (md "Mẫu Xuất danh sách") — 1 sheet "Thống kê chứng thư", xem {@link DocRegisterStatisticsSheet}.
     *
     * @param preparer họ tên tài khoản đăng nhập, ghi ở chân "NGƯỜI LẬP BIỂU"
     */
    public byte[] export(List<DocRegisterDto> rows, String preparer) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            new DocRegisterStatisticsSheet(workbook).write(rows, preparer);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi xuất file danh sách chứng thư: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể xuất file Excel", e);
        }
    }

    /**
     * File mẫu để nhập (md: "1 dòng tiêu đề gồm nhãn các cột nhập được"): đủ {@link ImportColumn}, trường bắt buộc có
     * " (*)" — đúng tiêu đề file tham chiếu BA. Người dùng điền từ dòng 2.
     */
    public byte[] buildTemplate() {
        ImportColumn[] columns = ImportColumn.values();
        String[] headers = Arrays.stream(columns).map(ImportColumn::templateLabel).toArray(String[]::new);
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet(SHEET_NAME);
            writeHeader(workbook, sheet, headers);
            // Mọi cột trừ Số lượng định dạng Text: giữ số 0 đầu của mã ("00123"), và ngày gõ "10/06/2026" ở lại đúng dạng
            // dd/mm/yyyy thay vì bị Excel (theo vùng miền máy) đọc thành tháng/ngày.
            CellStyle text = workbook.createCellStyle();
            text.setDataFormat(workbook.createDataFormat().getFormat("@"));
            for (int i = 0; i < columns.length; i++) {
                if (columns[i] != ImportColumn.QUANTITY) {
                    sheet.setDefaultColumnStyle(i, text);
                }
                sheet.autoSizeColumn(i);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            log.error("Lỗi sinh file mẫu nhập chứng thư: {}", e.getMessage(), e);
            throw new IllegalStateException("Không thể sinh file mẫu", e);
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Đọc file nhập (.xlsx / .xls)
    // ---------------------------------------------------------------------------------------------------------------

    /** Đuôi file được nhận — md "Vùng chọn file": "Chỉ nhận .xlsx, .xls". */
    public static boolean isSupported(String fileName) {
        String ext = extension(fileName);
        return "xlsx".equals(ext) || "xls".equals(ext);
    }

    /**
     * Đọc sheet đầu tiên: dòng 1 là tiêu đề, các dòng sau là dữ liệu (bỏ dòng trống hoàn toàn). Không có dòng dữ liệu nào
     * thì trả danh sách rỗng (service báo "File không có dữ liệu") TRƯỚC khi xét tiêu đề — đúng thứ tự md.
     *
     * @throws HeaderException       khi thiếu cột bắt buộc hoặc có cột lạ
     * @throws ImportException       khi file quá lớn / ô quá dài — có khóa message cho người dùng
     * @throws IllegalStateException khi không đọc được file (hỏng, sai định dạng)
     */
    public List<ImportRow> read(MultipartFile file) {
        String name = file.getOriginalFilename();
        try (InputStream is = file.getInputStream(); Workbook workbook = WorkbookFactory.create(is)) {
            return readSheet(workbook.getSheetAt(0));
        } catch (ImportException e) {
            throw e;
        } catch (IOException | RuntimeException e) {
            log.error("Lỗi đọc file nhập chứng thư '{}': {}", name, e.getMessage(), e);
            throw new IllegalStateException("Không đọc được file", e);
        }
    }

    private List<ImportRow> readSheet(Sheet sheet) {
        if (sheet.getLastRowNum() > MAX_SHEET_ROWS) {
            throw new ImportException("docRegister.import.file.tooManyRows", MAX_IMPORT_ROWS);
        }
        Row headerRow = sheet.getRow(0);
        List<String> headers = new ArrayList<>();
        for (int c = 0; headerRow != null && c < headerRow.getLastCellNum(); c++) {
            headers.add(checkLength(cellText(headerRow.getCell(c), false), 1));
        }
        Map<Integer, ImportColumn> columns = new LinkedHashMap<>();
        List<String> invalid = new ArrayList<>();
        mapHeaders(headers, columns, invalid);

        List<ImportRow> rows = new ArrayList<>();
        for (int r = 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row != null) {
                readRow(row, r + 1, headers, columns, invalid, rows);
            }
        }
        if (!rows.isEmpty()) {
            verifyHeader(columns.values(), invalid);
        }
        return rows;
    }

    /**
     * Ánh xạ cột theo nhãn. Tiêu đề không khớp nhãn nào là cột lạ; tiêu đề trống bỏ qua (trừ khi cột đó có dữ liệu — xem
     * {@link #readRow}); cùng một nhãn lặp lại thì lấy cột đầu tiên.
     */
    static void mapHeaders(List<String> headers, Map<Integer, ImportColumn> columns, List<String> invalid) {
        for (int c = 0; c < headers.size(); c++) {
            String text = headers.get(c);
            if (text.isBlank()) {
                continue;
            }
            ImportColumn column = ImportColumn.BY_KEY.get(headerKey(text));
            if (column == null) {
                invalid.add(text.trim());
            } else if (!columns.containsValue(column)) {
                columns.put(c, column);
            }
        }
    }

    /** Đọc một dòng: giữ chữ các cột đã nhận; dòng có chữ ở cột không có tiêu đề thì cột đó là "cột không hợp lệ". */
    private void readRow(Row row, int line, List<String> headers, Map<Integer, ImportColumn> columns, List<String> invalid,
            List<ImportRow> rows) {
        Map<ImportColumn, String> cells = new EnumMap<>(ImportColumn.class);
        boolean hasData = false;
        for (int c = 0; c < Math.max(headers.size(), row.getLastCellNum()); c++) {
            ImportColumn column = columns.get(c);
            String text = checkLength(cellText(row.getCell(c), column == ImportColumn.QUANTITY), line);
            if (text.isBlank()) {
                continue;
            }
            hasData = true;
            if (column != null) {
                cells.put(column, text);
            } else if (c >= headers.size() || headers.get(c).isBlank()) {
                String unnamed = "Cột " + CellReference.convertNumToColString(c);
                if (!invalid.contains(unnamed)) {
                    invalid.add(unnamed);
                }
            }
        }
        // Dòng trống hoàn toàn (Excel hay để lại) — bỏ qua, không tính là lỗi.
        if (hasData) {
            if (rows.size() >= MAX_IMPORT_ROWS) {
                throw new ImportException("docRegister.import.file.tooManyRows", MAX_IMPORT_ROWS);
            }
            rows.add(new ImportRow(line, cells));
        }
    }

    /** Thiếu cột bắt buộc (ghi đúng tiêu đề file mẫu, có " (*)") hoặc có cột lạ ⇒ từ chối cả file. */
    static void verifyHeader(Collection<ImportColumn> present, List<String> invalid) {
        List<String> missing = Arrays.stream(ImportColumn.values())
                .filter(column -> column.required && !present.contains(column))
                .map(ImportColumn::templateLabel)
                .toList();
        if (!missing.isEmpty() || !invalid.isEmpty()) {
            throw new HeaderException(missing, invalid);
        }
    }

    /**
     * Khóa so nhãn cột: bỏ hậu tố "(*)", gộp khoảng trắng, coi các kiểu gạch nối giữa nhãn là một, không phân biệt hoa/thường
     * (prototype {@code boDauSao}). Chuẩn hóa NFC vì Excel trên macOS có thể lưu chữ có dấu ở dạng tổ hợp.
     */
    static String headerKey(String text) {
        String key = Normalizer.normalize(text == null ? "" : text, Normalizer.Form.NFC).replaceAll("\\s+", " ").trim();
        if (key.endsWith("(*)")) {
            key = key.substring(0, key.length() - 3).trim();
        }
        return LABEL_DASH.matcher(key).replaceAll(" — ").toLowerCase(Locale.ROOT);
    }

    private String checkLength(String text, int line) {
        if (text.length() > MAX_CELL_CHARS) {
            throw new ImportException("docRegister.import.file.cellTooLong", line);
        }
        return text;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tách CSV — KHÔNG dùng cho file nhập chứng thư (md chỉ nhận Excel); giữ cho QualityCriteriaExcelHelper dùng chung
    // ---------------------------------------------------------------------------------------------------------------

    /**
     * Giải mã CSV: UTF-8 nếu byte hợp lệ; không thì Windows-1258 — bảng mã ANSI tiếng Việt mà Excel dùng khi lưu mục "CSV
     * (Comma delimited)" trên Windows tiếng Việt (giải UTF-8 cứng thì chữ có dấu vỡ và mọi phép tra tên báo "không tìm
     * thấy" dù tên đúng); JDK không có bảng mã đó thì ISO-8859-1.
     */
    static String decodeCsv(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException e) {
            try {
                return new String(bytes, Charset.forName("windows-1258"));
            } catch (RuntimeException unsupported) {
                return new String(bytes, StandardCharsets.ISO_8859_1);
            }
        }
    }

    /**
     * Tách CSV theo RFC 4180: ô trong dấu nháy kép được chứa dấu phân cách và xuống dòng, hai nháy liền nhau là một nháy.
     * Dấu phân cách tự dò ở dòng tiêu đề trong {@code , ; Tab} (Excel tiếng Việt xuất {@code ;}). Bỏ BOM đầu file.
     *
     * <p>Dòng trống hoàn toàn KHÔNG được giữ lại (file toàn xuống dòng không được cấp phát theo số dòng) nhưng số dòng
     * vật lý vẫn được đếm đúng để báo "Dòng n". Quá {@link #MAX_IMPORT_ROWS} dòng có chữ thì dừng ngay.</p>
     *
     * @return các dòng có chữ, theo thứ tự; phần tử đầu là dòng tiêu đề
     */
    static List<CsvRecord> parseCsv(String text) {
        String content = text == null ? "" : text;
        if (!content.isEmpty() && content.charAt(0) == BOM) {
            content = content.substring(1);
        }
        return new CsvParser(content, detectDelimiter(content)).parse();
    }

    /**
     * Bộ tách CSV RFC 4180 theo trạng thái (vị trí đọc, dòng vật lý, ô đang dựng). Tách khỏi {@link #parseCsv} để mỗi bước
     * ({@code readQuoted()}, {@code endCell()}, {@code endRecord(char)}) là một hàm nhỏ; hành vi giữ nguyên: nháy kép
     * mở ô ở bất kỳ vị trí nào, {@code ""} là một nháy, CRLF/CR/LF đều là hết dòng, dòng trống không được giữ.
     */
    private static final class CsvParser {
        private final String content;
        private final char delimiter;
        private final List<CsvRecord> records = new ArrayList<>();
        private final StringBuilder cell = new StringBuilder();
        private List<String> current = new ArrayList<>();
        private int pos;
        /** Số dòng vật lý hiện tại (đếm cả dòng trống và xuống dòng nằm trong ô có nháy kép). */
        private int line = 1;
        /** Dòng vật lý nơi dòng CSV đang dựng bắt đầu. */
        private int recordLine = 1;

        CsvParser(String content, char delimiter) {
            this.content = content;
            this.delimiter = delimiter;
        }

        List<CsvRecord> parse() {
            while (pos < content.length()) {
                char ch = content.charAt(pos++);
                if (ch == '"') {
                    readQuoted();
                } else if (ch == delimiter) {
                    endCell();
                } else if (ch == '\r' || ch == '\n') {
                    endRecord(ch);
                } else {
                    appendUnquoted(ch);
                }
            }
            if (!cell.isEmpty() || !current.isEmpty()) {
                endCell();
                addRecord(records, recordLine, current);
            }
            return records;
        }

        /** Đọc nội dung trong nháy kép tới nháy đóng (hoặc hết file); {@code ""} là một nháy; xuống dòng trong ô vẫn tính dòng. */
        private void readQuoted() {
            while (pos < content.length()) {
                char ch = content.charAt(pos++);
                if (ch != '"') {
                    if (ch == '\n') {
                        line++;
                    }
                    cell.append(ch);
                } else if (pos < content.length() && content.charAt(pos) == '"') {
                    cell.append('"');
                    pos++;
                } else {
                    return;
                }
            }
        }

        private void endCell() {
            current.add(cell.toString());
            cell.setLength(0);
        }

        /** Hết dòng CSV: {@code \r\n} chỉ tính một lần xuống dòng. */
        private void endRecord(char ch) {
            if (ch == '\r' && pos < content.length() && content.charAt(pos) == '\n') {
                pos++;
            }
            endCell();
            addRecord(records, recordLine, current);
            current = new ArrayList<>();
            line++;
            recordLine = line;
        }

        private void appendUnquoted(char ch) {
            cell.append(ch);
            if (cell.length() > MAX_CELL_CHARS) {
                throw new ImportException("docRegister.import.file.cellTooLong", recordLine);
            }
        }

        private static void addRecord(List<CsvRecord> records, int line, List<String> cells) {
            CsvRecord csvRecord = new CsvRecord(line, cells);
            if (csvRecord.isBlank()) {
                return;
            }
            // +1: phần tử đầu là dòng tiêu đề.
            if (records.size() > MAX_IMPORT_ROWS) {
                throw new ImportException("docRegister.import.file.tooManyRows", MAX_IMPORT_ROWS);
            }
            records.add(csvRecord);
        }
    }

    /** Số lần xuất hiện của từng dấu phân cách ứng viên ở dòng đầu (ngoài dấu nháy). */
    private record DelimiterCounts(int comma, int semicolon, int tab) {
        /** Dấu xuất hiện nhiều nhất; hòa thì ưu tiên dấu phẩy, rồi chấm phẩy. */
        char dominant() {
            if (semicolon > comma && semicolon >= tab) {
                return ';';
            }
            // Tới đây chấm phẩy không thắng nên (tab > comma) đã kéo theo (tab > semicolon).
            return tab > comma ? '\t' : ',';
        }
    }

    /** Dấu phân cách = ký tự xuất hiện nhiều nhất (ngoài dấu nháy) ở dòng đầu trong {@code , ; Tab}; mặc định dấu phẩy. */
    private static char detectDelimiter(String content) {
        return countDelimitersInFirstLine(content).dominant();
    }

    private static DelimiterCounts countDelimitersInFirstLine(String content) {
        int comma = 0;
        int semicolon = 0;
        int tab = 0;
        boolean quoted = false;
        for (int i = 0; i < content.length(); i++) {
            char ch = content.charAt(i);
            if (ch == '"') {
                quoted = !quoted;
            } else if (!quoted) {
                if (ch == '\n' || ch == '\r') {
                    break;
                }
                switch (ch) {
                    case ',' -> comma++;
                    case ';' -> semicolon++;
                    case '\t' -> tab++;
                    default -> {
                        // ký tự thường: không phải dấu phân cách ứng viên
                    }
                }
            }
        }
        return new DelimiterCounts(comma, semicolon, tab);
    }

    private static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).trim().toLowerCase(Locale.ROOT);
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
     * Chữ của ô: ô ngày → dd/MM/yyyy; ô số → bỏ ".0" thừa ("12345.0" của số hợp đồng toàn số); công thức → giá trị đã tính.
     *
     * @param quantityColumn ô thuộc cột Số lượng (xem {@link #numericText})
     */
    private String cellText(Cell cell, boolean quantityColumn) {
        if (cell == null) {
            return "";
        }
        CellType type = cell.getCellType() == CellType.FORMULA ? cell.getCachedFormulaResultType() : cell.getCellType();
        return switch (type) {
            case STRING -> cell.getStringCellValue().trim();
            case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                    ? cell.getLocalDateTimeCellValue().toLocalDate().format(DATE_FORMAT)
                    : numericText(cell.getNumericCellValue(), quantityColumn);
            case BOOLEAN -> String.valueOf(cell.getBooleanCellValue());
            default -> "";
        };
    }

    /**
     * Ô SỐ → chuỗi thập phân dùng dấu chấm. Ô số không có gì mơ hồ (Excel đã đọc nó là một con số), nhưng bộ đọc Số lượng
     * của service coi chuỗi "1.234" có thể là 1234 (dấu chấm ngăn nghìn) và từ chối — nên số thật 12,345 tấn bị báo lỗi.
     * Với cột Số lượng, dạng đúng {@code ddd.ddd} được thêm một số 0 cuối ("12.3450", giá trị không đổi) để luôn được hiểu
     * là số thập phân. Chỉ làm ở cột Số lượng: các cột chữ (số hợp đồng, số chứng thư...) phải giữ nguyên.
     */
    static String numericText(double value, boolean quantityColumn) {
        String text = BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
        return quantityColumn && THREE_DECIMALS.matcher(text).matches() ? text + "0" : text;
    }
}
