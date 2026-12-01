package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.inventory.dto.DocRegisterDto;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

import java.math.BigDecimal;
import java.text.Collator;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Sheet "Thống kê chứng thư" của nút Xuất danh sách — mẫu "THỐNG KÊ THÔNG TIN CHI TIẾT VỀ CHỨNG THƯ GIÁM ĐỊNH CHẤT LƯỢNG VÀ
 * PHIẾU AN TOÀN THỰC PHẨM … NHẬP NĂM …" (md 6-Quan-ly-chung-thu.md "Mẫu Xuất danh sách"; prototype
 * {@code Tra-cuu-chung-tu/xuat-thong-ke-chung-thu.js}; file đích BA {@code Xuat-chung-thu-CTGD-Gao-2026.xlsx}).
 *
 * <p>Bố cục: tiêu đề đơn vị + tên báo cáo · tiêu đề cột 3 tầng + dòng số thứ tự cột · dòng Tổng cộng · nhóm theo Chi cục
 * (dòng nền xanh) · gộp ô STT + tên theo Điểm kho · mỗi HỢP ĐỒNG (Chi cục + Điểm kho + Số HĐ) 2 dòng: trên = chứng thư giám
 * định, dưới = phiếu ATTP; cột chung của hợp đồng gộp 2 dòng · chân ký.</p>
 *
 * <p>Một thể hiện cho MỘT lần xuất (giữ bộ nhớ đệm kiểu ô của workbook đang dựng).</p>
 */
final class DocRegisterStatisticsSheet {

    static final String SHEET_NAME = "Thống kê chứng thư";

    private static final int COLUMNS = 16;
    private static final String FONT = "Times New Roman";
    private static final byte[] GROUP_FILL = {(byte) 0xDC, (byte) 0xE6, (byte) 0xF1};
    /** Độ rộng cột (ký tự) như prototype / file đích BA. */
    private static final int[] WIDTHS = {5, 16, 16, 24, 20, 11, 9, 9, 10, 10, 20, 10, 20, 10, 10, 14};
    /** Dòng số thứ tự cột của mẫu (cột cuối đánh số 18 như file gốc của Ban). */
    private static final int[] COLUMN_NUMBERS = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 18};
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    /** Loại chứng từ là phiếu ATTP (md: "Loại chứng từ chứa 'phiếu'/'ATTP'"). */
    private static final Pattern FOOD_SAFETY_TYPE = Pattern.compile("phiếu|attp", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.CANON_EQ);
    /** Số khu vực La Mã ở cuối tên Chi cục ("Chi cục DTNN Khu vực III") để sắp theo khu vực. */
    private static final Pattern REGION = Pattern.compile("khu vực\\s+([IVX]+)\\s*$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.CANON_EQ);
    private static final Pattern NUMBER_CHUNK = Pattern.compile("\\d+|\\D+");
    private static final Pattern TRAILING_TE = Pattern.compile("\\s+tẻ$", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE | Pattern.CANON_EQ);
    private static final Collator COLLATOR = Collator.getInstance(Locale.forLanguageTag("vi"));

    private final XSSFWorkbook workbook;
    private final Sheet sheet;
    private final Map<String, CellStyle> styles = new HashMap<>();

    /** Kiểu chữ/khung của một ô: cỡ chữ, đậm/nghiêng/gạch chân, căn trái, có viền, nền xanh, định dạng số. */
    private record Look(int size, boolean bold, boolean italic, boolean underline, boolean left, boolean border,
            boolean fill, String numberFormat) {
        static final Look CELL = new Look(10, false, false, false, false, true, false, null);
        static final Look HEAD = new Look(10, true, false, false, false, true, false, null);

        Look withBold() {
            return new Look(size, true, italic, underline, left, border, fill, numberFormat);
        }

        Look withSize(int newSize) {
            return new Look(newSize, bold, italic, underline, left, border, fill, numberFormat);
        }

        Look withoutBorder() {
            return new Look(size, bold, italic, underline, left, false, fill, numberFormat);
        }

        Look withGroupFill() {
            return new Look(size, true, italic, underline, left, border, true, numberFormat);
        }

        Look alignLeft() {
            return new Look(size, bold, italic, underline, true, border, fill, numberFormat);
        }

        Look withNumberFormat(String format) {
            return new Look(size, bold, italic, underline, left, border, fill, format);
        }

        Look withItalic() {
            return new Look(size, bold, true, underline, left, border, fill, numberFormat);
        }

        Look withUnderline() {
            return new Look(size, bold, italic, true, left, border, fill, numberFormat);
        }
    }

    /** Một cặp dòng của hợp đồng: chứng thư giám định (trên) và phiếu ATTP (dưới); thiếu bản nào thì {@code null}. */
    private record Pair(DocRegisterDto certificate, DocRegisterDto foodSafety) {
        DocRegisterDto any() {
            return certificate != null ? certificate : foodSafety;
        }
    }

    private record Site(String name, List<Pair> pairs) {
    }

    private record Branch(String name, List<Site> sites) {
        long certificates() {
            return sites.stream().flatMap(s -> s.pairs().stream()).filter(p -> p.certificate() != null).count();
        }

        BigDecimal quantity() {
            return sites.stream().flatMap(s -> s.pairs().stream()).map(DocRegisterStatisticsSheet::quantityOf)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }
    }

    DocRegisterStatisticsSheet(XSSFWorkbook workbook) {
        this.workbook = workbook;
        this.sheet = workbook.createSheet(SHEET_NAME);
    }

    /** Dựng sheet từ danh sách đang lọc; {@code preparer} = họ tên tài khoản đăng nhập (chân "NGƯỜI LẬP BIỂU"). */
    void write(List<DocRegisterDto> rows, String preparer) {
        List<Branch> branches = group(rows);
        String goods = reportGoodsName(rows);

        writeTitle(goods, reportYear(rows));
        writeHeader(goods);
        int r = writeTotal(branches);
        for (int b = 0; b < branches.size(); b++) {
            r = writeBranch(branches.get(b), b + 1, r + 1);
        }
        writeFooter(r + 3, preparer);
        for (int c = 0; c < COLUMNS; c++) {
            sheet.setColumnWidth(c, (int) Math.round((WIDTHS[c] + 0.83) * 256));
        }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Các khối của mẫu
    // ---------------------------------------------------------------------------------------------------------------

    private void writeTitle(String goods, int year) {
        Look title = Look.CELL.withoutBorder().withSize(11);
        put(0, 0, "CỤC DỰ TRỮ NHÀ NƯỚC", title);
        merge(0, 0, 0, 3);
        put(1, 0, "BAN KHOA HỌC VÀ CÔNG NGHỆ BẢO QUẢN", title.withBold().withUnderline());
        merge(1, 0, 1, 3);
        String report = "THỐNG KÊ THÔNG TIN CHI TIẾT VỀ CHỨNG THƯ GIÁM ĐỊNH CHẤT LƯỢNG VÀ PHIẾU AN TOÀN THỰC PHẨM "
                + goods + " NHẬP NĂM " + year;
        put(3, 0, report.toUpperCase(Locale.forLanguageTag("vi")), Look.CELL.withoutBorder().withSize(13).withBold());
        merge(3, 0, 3, COLUMNS - 1);
        row(3).setHeightInPoints(36);
    }

    /** Tiêu đề cột 3 tầng (dòng 6-8) + dòng số thứ tự cột (dòng 9). */
    private void writeHeader(String goods) {
        int r = 5;
        String[][] spanning = {
                {"0", "STT"}, {"1", "Chi Cục DTNNKV /địa điểm nhập " + goods.toLowerCase(Locale.forLanguageTag("vi"))},
                {"2", "Nhà cung cấp"}, {"5", "Ngày cấp chứng thư/phiếu ATTP"}, {"6", "Số lượng hàng GĐ (tấn)"},
                {"12", "Địa điểm giám định"}, {"13", "Ngày đơn vị báo cáo"}, {"14", "Gói thầu"}, {"15", "Ghi chú"}};
        for (String[] column : spanning) {
            int c = Integer.parseInt(column[0]);
            put(r, c, column[1], Look.HEAD);
            merge(r, c, r + 2, c);
        }
        put(r, 3, "Tổ chức giám định", Look.HEAD);
        merge(r, 3, r + 1, 3);
        put(r + 2, 3, "Tổ chức thử nghiệm", Look.HEAD);
        put(r, 4, "Số chứng thư", Look.HEAD);
        merge(r, 4, r + 1, 4);
        put(r + 2, 4, "Số phiếu ATTP", Look.HEAD);
        put(r, 7, "Thời gian giám định", Look.HEAD);
        merge(r, 7, r, 9);
        put(r + 1, 7, "Chỉ tiêu cơ lý", Look.HEAD);
        merge(r + 1, 7, r + 2, 7);
        put(r + 1, 8, "Chỉ tiêu ATTP", Look.HEAD);
        merge(r + 1, 8, r + 1, 9);
        put(r + 2, 8, "Ngày nhận", Look.HEAD);
        put(r + 2, 9, "Ngày trả KQ", Look.HEAD);
        put(r, 10, "Hợp đồng", Look.HEAD);
        merge(r, 10, r, 11);
        put(r + 1, 10, "Số HĐ", Look.HEAD);
        merge(r + 1, 10, r + 2, 10);
        put(r + 1, 11, "Thời gian ký HĐ", Look.HEAD);
        merge(r + 1, 11, r + 2, 11);
        frame(r, r + 2, Look.HEAD);
        for (int c = 0; c < COLUMNS; c++) {
            put(r + 3, c, COLUMN_NUMBERS[c], Look.CELL.withSize(9));
        }
    }

    /** Dòng Tổng cộng (số chứng thư giám định + tổng số lượng) và một dòng trống có khung như mẫu; trả dòng cuối. */
    private int writeTotal(List<Branch> branches) {
        int r = 9;
        Look total = Look.CELL.withSize(11).withBold();
        put(r, 0, "Tổng cộng", total);
        merge(r, 0, r, 2);
        put(r, 4, branches.stream().mapToLong(Branch::certificates).sum(), total);
        BigDecimal quantity = branches.stream().map(Branch::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        put(r, 6, quantity, total);
        frame(r, r + 1, Look.CELL);
        return r + 1;
    }

    /** Dòng nền xanh của Chi cục rồi các Điểm kho; trả dòng cuối đã ghi. */
    private int writeBranch(Branch branch, int index, int start) {
        Look group = Look.CELL.withGroupFill();
        put(start, 0, index, group);
        put(start, 1, branch.name(), group.alignLeft());
        merge(start, 1, start, 3);
        put(start, 4, branch.certificates(), group);
        put(start, 6, branch.quantity(), group);
        frame(start, start, group);
        int r = start;
        for (int s = 0; s < branch.sites().size(); s++) {
            Site site = branch.sites().get(s);
            int first = r + 1;
            for (Pair pair : site.pairs()) {
                writePair(pair, r + 1);
                r += 2;
            }
            put(first, 0, s + 1, Look.CELL);
            merge(first, 0, r, 0);
            put(first, 1, site.name(), Look.CELL);
            merge(first, 1, r, 1);
            frame(first, r, Look.CELL);
        }
        return r;
    }

    /**
     * Một hợp đồng 2 dòng: trên = CHỨNG THƯ (tổ chức giám định, số, ngày cấp, thời gian giám định gộp 3 cột) chỉ lấy từ bản
     * ghi chứng thư; dưới = PHIẾU ATTP (tổ chức thử nghiệm, số phiếu, ngày cấp, ngày nhận / trả KQ) chỉ lấy từ bản ghi
     * phiếu. Thiếu bản ghi nào thì dòng đó để trống (md: không lấy dữ liệu của bản ghi kia).
     */
    private void writePair(Pair pair, int a) {
        int b = a + 1;
        DocRegisterDto shared = pair.any();
        DocRegisterDto certificate = pair.certificate();
        DocRegisterDto foodSafety = pair.foodSafety();

        putMerged(a, 2, shared.getSupplierName());
        put(a, 3, certificate == null ? null : certificate.getInspectionOrg(), Look.CELL);
        put(b, 3, foodSafety == null ? null : foodSafety.getTestOrg(), Look.CELL);
        put(a, 4, certificate == null ? null : certificate.getDocNo(), Look.CELL);
        put(b, 4, foodSafety == null ? null : foodSafety.getDocNo(), Look.CELL);
        put(a, 5, certificate == null ? null : date(certificate.getDocDate()), Look.CELL);
        put(b, 5, foodSafety == null ? null : date(foodSafety.getDocDate()), Look.CELL);
        put(a, 6, shared.getInspectedQty(), Look.CELL);
        merge(a, 6, b, 6);
        put(a, 7, certificate == null ? null : period(certificate.getPhysSampleDate(), certificate.getPhysResultDate()), Look.CELL);
        merge(a, 7, a, 9);
        put(b, 8, foodSafety == null ? null : date(foodSafety.getFoodSafetySampleDate()), Look.CELL);
        put(b, 9, foodSafety == null ? null : date(foodSafety.getFoodSafetyResultDate()), Look.CELL);
        putMerged(a, 10, shared.getContractNo());
        putMerged(a, 11, date(shared.getContractSignDate()));
        putMerged(a, 12, shared.getInspectionPlace());
        putMerged(a, 13, date(shared.getReportDate()));
        putMerged(a, 14, shared.getBidPackage());
        putMerged(a, 15, Stream.of(certificate, foodSafety).filter(Objects::nonNull).map(DocRegisterDto::getNote)
                .filter(note -> note != null && !note.isBlank()).collect(Collectors.joining("; ")));
    }

    private void writeFooter(int r, String preparer) {
        Look sign = Look.CELL.withoutBorder().withBold();
        put(r, 1, "NGƯỜI LẬP BIỂU", sign);
        merge(r, 1, r, 3);
        put(r, 10, "BAN KHOA HỌC VÀ CÔNG NGHỆ BẢO QUẢN", sign);
        merge(r, 10, r, 14);
        put(r + 1, 1, "(ký và ghi rõ họ tên)", Look.CELL.withoutBorder().withItalic());
        merge(r + 1, 1, r + 1, 3);
        put(r + 5, 1, preparer, sign);
        merge(r + 5, 1, r + 5, 3);
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Gom dữ liệu: Chi cục → Điểm kho → Hợp đồng → các cặp (chứng thư, phiếu ATTP)
    // ---------------------------------------------------------------------------------------------------------------

    private static List<Branch> group(List<DocRegisterDto> rows) {
        Map<String, Map<String, Map<String, List<List<DocRegisterDto>>>>> tree = new TreeMap<>(DocRegisterStatisticsSheet::compareBranch);
        for (DocRegisterDto row : rows) {
            List<List<DocRegisterDto>> contract = tree
                    .computeIfAbsent(text(row.getOrgUnitName()), k -> new TreeMap<>(DocRegisterStatisticsSheet::compareNatural))
                    .computeIfAbsent(text(siteName(row)), k -> new TreeMap<>(DocRegisterStatisticsSheet::compareNatural))
                    .computeIfAbsent(text(row.getContractNo()), k -> List.of(new ArrayList<>(), new ArrayList<>()));
            contract.get(isFoodSafety(row) ? 1 : 0).add(row);
        }
        List<Branch> branches = new ArrayList<>();
        tree.forEach((branchName, sites) -> {
            List<Site> siteList = new ArrayList<>();
            sites.forEach((siteName, contracts) -> {
                List<Pair> pairs = new ArrayList<>();
                contracts.values().forEach(contract -> pairs.addAll(pairsOf(contract.get(0), contract.get(1))));
                siteList.add(new Site(siteName, pairs));
            });
            branches.add(new Branch(branchName, siteList));
        });
        return branches;
    }

    /** Nhiều chứng thư / phiếu cùng hợp đồng → ghép lần lượt từng cặp (md). */
    private static List<Pair> pairsOf(List<DocRegisterDto> certificates, List<DocRegisterDto> foodSafety) {
        int count = Math.max(certificates.size(), foodSafety.size());
        List<Pair> pairs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            pairs.add(new Pair(i < certificates.size() ? certificates.get(i) : null,
                    i < foodSafety.size() ? foodSafety.get(i) : null));
        }
        return pairs;
    }

    static boolean isFoodSafety(DocRegisterDto row) {
        return row.getDocTypeName() != null && FOOD_SAFETY_TYPE.matcher(row.getDocTypeName()).find();
    }

    /**
     * &lt;Tên hàng&gt; của tên báo cáo (md): một tên hàng → tên đó bỏ chữ "tẻ" cuối ("Gạo tẻ" → "Gạo"); nhiều tên hàng cùng
     * một loại → tên loại hàng; còn lại → "hàng dự trữ quốc gia".
     */
    static String reportGoodsName(List<DocRegisterDto> rows) {
        Set<String> goods = distinct(rows.stream().map(DocRegisterDto::getGoodsName));
        if (goods.size() == 1) {
            return TRAILING_TE.matcher(goods.iterator().next()).replaceAll("");
        }
        Set<String> categories = distinct(rows.stream().map(DocRegisterDto::getGoodsCategoryName));
        return categories.size() == 1 ? categories.iterator().next() : "hàng dự trữ quốc gia";
    }

    /** &lt;Năm&gt; = năm lớn nhất của Ngày cấp; không có ngày nào → năm hiện tại. */
    static int reportYear(List<DocRegisterDto> rows) {
        return rows.stream().map(DocRegisterDto::getDocDate).filter(Objects::nonNull).mapToInt(LocalDate::getYear).max()
                .orElse(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH).getYear());
    }

    /** Chi cục sắp theo số khu vực La Mã ("Khu vực III" = 3); không có số thì xếp sau, rồi theo tên. */
    static int compareBranch(String a, String b) {
        int byRegion = Integer.compare(region(a), region(b));
        return byRegion != 0 ? byRegion : compareNatural(a, b);
    }

    private static int region(String branch) {
        Matcher matcher = REGION.matcher(branch == null ? "" : branch);
        return matcher.find() ? romanValue(matcher.group(1).toUpperCase(Locale.ROOT)) : Integer.MAX_VALUE;
    }

    static int romanValue(String roman) {
        int total = 0;
        int previous = 0;
        for (int i = roman.length() - 1; i >= 0; i--) {
            int value = switch (roman.charAt(i)) {
                case 'I' -> 1;
                case 'V' -> 5;
                case 'X' -> 10;
                default -> 0;
            };
            total += value < previous ? -value : value;
            previous = Math.max(previous, value);
        }
        return total;
    }

    /** So tên theo tiếng Việt, cụm số so theo giá trị ("ĐK2" trước "ĐK10") — như {@code localeCompare('vi', {numeric})}. */
    static int compareNatural(String a, String b) {
        List<String> left = chunks(a);
        List<String> right = chunks(b);
        for (int i = 0; i < Math.min(left.size(), right.size()); i++) {
            String x = left.get(i);
            String y = right.get(i);
            boolean numbers = Character.isDigit(x.charAt(0)) && Character.isDigit(y.charAt(0));
            int result = numbers ? new BigDecimal(x).compareTo(new BigDecimal(y)) : COLLATOR.compare(x, y);
            if (result != 0) {
                return result;
            }
        }
        return Integer.compare(left.size(), right.size());
    }

    private static List<String> chunks(String value) {
        List<String> parts = new ArrayList<>();
        Matcher matcher = NUMBER_CHUNK.matcher(value == null ? "" : value);
        while (matcher.find()) {
            parts.add(matcher.group());
        }
        return parts;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Ô và kiểu ô
    // ---------------------------------------------------------------------------------------------------------------

    private void putMerged(int r, int c, String value) {
        put(r, c, value, Look.CELL);
        merge(r, c, r + 1, c);
    }

    private void put(int r, int c, Object value, Look look) {
        Cell cell = row(r).createCell(c);
        if (value instanceof Number number) {
            BigDecimal decimal = new BigDecimal(number.toString());
            cell.setCellValue(decimal.doubleValue());
            // Số lượng: phân cách nghìn như mẫu; có phần lẻ thì giữ tối đa 3 số lẻ (NUMBER(18,3)).
            look = look.withNumberFormat(decimal.stripTrailingZeros().scale() > 0 ? "#,##0.###" : "#,##0");
        } else {
            cell.setCellValue(value == null ? "" : value.toString());
        }
        cell.setCellStyle(style(look));
    }

    /** Ô còn trống trong vùng [r1, r2] × 16 cột được tạo với kiểu {@code look} — để cả vùng có viền/nền như mẫu. */
    private void frame(int r1, int r2, Look look) {
        for (int r = r1; r <= r2; r++) {
            Row row = row(r);
            for (int c = 0; c < COLUMNS; c++) {
                if (row.getCell(c) == null) {
                    row.createCell(c).setCellStyle(style(look));
                }
            }
        }
    }

    private void merge(int r1, int c1, int r2, int c2) {
        if (r2 > r1 || c2 > c1) {
            sheet.addMergedRegion(new CellRangeAddress(r1, r2, c1, c2));
        }
    }

    private Row row(int r) {
        Row row = sheet.getRow(r);
        return row != null ? row : sheet.createRow(r);
    }

    private CellStyle style(Look look) {
        return styles.computeIfAbsent(look.toString(), key -> createStyle(look));
    }

    private CellStyle createStyle(Look look) {
        XSSFCellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setFontName(FONT);
        font.setFontHeightInPoints((short) look.size());
        font.setBold(look.bold());
        font.setItalic(look.italic());
        if (look.underline()) {
            font.setUnderline(Font.U_SINGLE);
        }
        style.setFont(font);
        style.setAlignment(look.left() ? HorizontalAlignment.LEFT : HorizontalAlignment.CENTER);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setWrapText(true);
        if (look.border()) {
            style.setBorderTop(BorderStyle.THIN);
            style.setBorderBottom(BorderStyle.THIN);
            style.setBorderLeft(BorderStyle.THIN);
            style.setBorderRight(BorderStyle.THIN);
        }
        if (look.fill()) {
            style.setFillForegroundColor(new XSSFColor(GROUP_FILL, null));
            style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        }
        if (look.numberFormat() != null) {
            style.setDataFormat(workbook.createDataFormat().getFormat(look.numberFormat()));
        }
        return style;
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Tiện ích
    // ---------------------------------------------------------------------------------------------------------------

    private static BigDecimal quantityOf(Pair pair) {
        BigDecimal quantity = pair.any().getInspectedQty();
        return quantity == null ? BigDecimal.ZERO : quantity;
    }

    private static String siteName(DocRegisterDto row) {
        return row.getWarehouseLabel() != null ? row.getWarehouseLabel() : row.getWarehouseName();
    }

    private static Set<String> distinct(Stream<String> values) {
        return values.filter(v -> v != null && !v.isBlank()).map(String::trim).collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String text(String value) {
        return value == null ? "" : value.trim();
    }

    private static String date(LocalDate value) {
        return value == null ? "" : value.format(DATE);
    }

    /** Khoảng ngày "dd/mm/yyyy - dd/mm/yyyy"; chỉ có một ngày thì ngày đó; không có thì trống (prototype {@code khoang}). */
    static String period(LocalDate from, LocalDate to) {
        return Stream.of(from, to).filter(Objects::nonNull).map(DocRegisterStatisticsSheet::date)
                .collect(Collectors.joining(" - "));
    }
}
