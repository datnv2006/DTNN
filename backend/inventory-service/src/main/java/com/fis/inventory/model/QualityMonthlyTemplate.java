package com.fis.inventory.model;

import java.util.List;
import java.util.Locale;
import java.util.function.UnaryOperator;

/**
 * Mẫu "Import báo cáo chất lượng theo tháng" (md {@code 7-Import_du_lieu_hang/Import_du_lieu_gao.md}): Gạo, Thóc, Muối.
 *
 * <p>MỘT chỗ khai cho cả màn: cột file nhập (thứ tự cột A→…), tiêu đề nhiều tầng của file mẫu, cột + tiêu đề của bảng /
 * file xuất, cột cộng thành Tổng, cột quyết định An toàn. FE vẽ bảng + popup Sửa/Xem từ chính khai báo này (qua
 * {@code GET /quality-monthly-result/meta}), file Excel dựng ở BE từ nó — nên thêm mẫu cho tên hàng mới (md "Thêm loại
 * hàng có mẫu import") chỉ là thêm một hằng ở đây + mã mẫu ở CHECK của {@code QUALITY_MONTHLY_RESULT.TEMPLATE_CODE}.</p>
 *
 * <p>Nhãn có thể chứa biến {@code {LOẠI:MÃ|chữ dự phòng}} (vd {@code {PADDY_SPEC:0|Đổ rời}}): tên theo bản ghi Danh mục
 * dùng chung, không có bản ghi thì dùng chữ dự phòng — xem {@link #resolve(UnaryOperator)}. Thêm {@code |lower} sau chữ dự
 * phòng để ép tên theo bản ghi về chữ thường ({@code {UNIT:11|tấn|lower}}).</p>
 */
public record QualityMonthlyTemplate(
        String code,
        String name,
        String sheetName,
        String templateFileName,
        List<String> goodsNames,
        String unitLabel,
        List<InputColumn> inputs,
        List<List<String>> importHeader,
        List<String> importMerges,
        List<Integer> importWidths,
        List<Integer> importHeights,
        List<String> importAligns,
        List<List<HeaderCell>> tableHeader,
        List<TableColumn> tableColumns,
        List<Integer> exportWidths,
        List<String> quantityCodes,
        List<String> safetyCodes,
        String liveInsectCode,
        String conclusionUsedFor) {

    // ------------------------------------------------------------------------------------------------ mã đặc biệt

    /** {@code COL_CODE} dành cho cột KHÔNG nằm ở bảng _VALUE (Mã Kho / Mã ngăn-lô chỉ để tra vị trí). */
    public static final String COL_BUILDING = "MA_KHO";
    public static final String COL_LOT = "MA_NGAN_LO";
    /** Hai cột này lưu ở bảng cha ({@code CHECK_DATE}, {@code NOTE}) chứ không ở _VALUE. */
    public static final String COL_CHECK_DATE = "CHECK_DATE";
    public static final String COL_NOTE = "NOTE";
    public static final String COL_CONCLUSION = "CONCLUSION_CODE";

    /** Giá trị mã kết luận hợp lệ (md: "chỉ nhận số 0 hoặc 1"). */
    public static final List<String> CONCLUSION_CODES = List.of("0", "1");

    private static final String KL = " (nhập mã ở sheet DM kết luận: 0 Đạt / 1 Không đạt)";
    private static final String DOT = "{PADDY_SPEC:0|Đổ rời}";
    private static final String BAG = "{PADDY_SPEC:1|Đóng bao}";
    /** Danh mục UNIT mã 11 tên "Tấn" nhưng md ghi nguyên văn "ĐVT: tấn" — `lower` ép chữ thường khi lấy theo bản ghi. */
    private static final String UNIT_TON = "ĐVT: {UNIT:11|tấn|lower}";

    // ------------------------------------------------------------------------------------------------ kiểu dữ liệu

    /** Kiểu của một cột nhập. */
    public enum ColumnType {
        /** Mã nhà kho (cột A). */
        WAREHOUSE_CODE,
        /** Mã ngăn / lô (cột B). */
        LOT_CODE,
        NUMBER,
        TEXT,
        DATE,
        /** Mã 0/1 của Danh mục dùng chung {@code CONC_OF_IND}. */
        CODE
    }

    /**
     * Một cột của file nhập, theo thứ tự cột. {@code label} là nhãn cột trong file / popup / câu báo lỗi;
     * {@code maxLength} chỉ có nghĩa với {@code TEXT} (ký tự).
     */
    public record InputColumn(String code, String label, ColumnType type, boolean required, int maxLength) {
        public boolean isLocation() {
            return type == ColumnType.WAREHOUSE_CODE || type == ColumnType.LOT_CODE;
        }

        /** Cột có chỗ trong bảng _VALUE (số, chữ, mã) — ngày kiểm tra và ghi chú nằm ở bảng cha. */
        public boolean storedAsValue() {
            return !isLocation() && !COL_CHECK_DATE.equals(code) && !COL_NOTE.equals(code);
        }
    }

    /** Một ô của tiêu đề bảng; {@code columnKey} chỉ có ở ô LÁ (ô nhóm không có cột dữ liệu). */
    public record HeaderCell(String label, int colSpan, int rowSpan, String columnKey) {
    }

    /** Cách vẽ một cột lá của bảng. */
    public enum Kind {
        TEXT, NUMBER, DATE, CENTER
    }

    /**
     * Cột lá của bảng / file xuất. {@code decimals} null = số bỏ số 0 thừa (tối đa 5 chữ số lẻ);
     * {@code warning} = tô cảnh báo khi khác 0 (cột Không an toàn); {@code secondaryKey} = dòng chữ nhỏ dưới giá trị
     * (mã ngăn/lô dưới tên).
     */
    public record TableColumn(String key, Kind kind, Integer decimals, boolean warning, String secondaryKey) {
    }

    // ------------------------------------------------------------------------------------------------ tra cứu

    public InputColumn input(String columnCode) {
        return inputs.stream().filter(c -> c.code().equals(columnCode)).findFirst().orElse(null);
    }

    /** Cột người dùng nhập ở popup Sửa (bỏ Mã Kho / Mã ngăn-lô — vị trí chọn bằng cây). */
    public List<InputColumn> editableColumns() {
        return inputs.stream().filter(c -> !c.isLocation()).toList();
    }

    /** Tên hàng của mẫu có khớp {@code normalizedName} (đã bỏ dấu, thường hoá) không. */
    public boolean appliesTo(String normalizedName) {
        return goodsNames.stream().anyMatch(n -> normalize(n).equals(normalizedName));
    }

    /** Khoá so tên hàng: bỏ dấu, thường hoá, gộp khoảng trắng — cùng cách với ô tìm gần đúng của màn. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = java.text.Normalizer.normalize(text.trim(), java.text.Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    public static QualityMonthlyTemplate byCode(String templateCode) {
        for (QualityMonthlyTemplate template : ALL) {
            if (template.code().equalsIgnoreCase(templateCode)) {
                return template;
            }
        }
        return null;
    }

    /** Mẫu áp dụng cho một tên hàng, hoặc {@code null} khi tên hàng chưa có mẫu import. */
    public static QualityMonthlyTemplate forGoodsName(String goodsName) {
        String key = normalize(goodsName);
        for (QualityMonthlyTemplate template : ALL) {
            if (template.appliesTo(key)) {
                return template;
            }
        }
        return null;
    }

    /**
     * Bản đã thay biến {@code {LOẠI:MÃ|dự phòng}} trong mọi nhãn. {@code lookup} nhận {@code "LOẠI:MÃ"} và trả tên bản
     * ghi Danh mục dùng chung (null/rỗng = dùng chữ dự phòng).
     */
    public QualityMonthlyTemplate resolve(UnaryOperator<String> lookup) {
        return new QualityMonthlyTemplate(code, name, sheetName, templateFileName, goodsNames,
                substitute(unitLabel, lookup),
                inputs.stream().map(c -> new InputColumn(c.code(), substitute(c.label(), lookup), c.type(), c.required(),
                        c.maxLength())).toList(),
                importHeader.stream().map(row -> row.stream().map(cell -> substitute(cell, lookup)).toList()).toList(),
                importMerges, importWidths, importHeights, importAligns,
                tableHeader.stream().map(row -> row.stream().map(cell -> new HeaderCell(substitute(cell.label(), lookup),
                        cell.colSpan(), cell.rowSpan(), cell.columnKey())).toList()).toList(),
                tableColumns, exportWidths, quantityCodes, safetyCodes, liveInsectCode, conclusionUsedFor);
    }

    /** Thay các biến {@code {LOẠI:MÃ|dự phòng}} trong một chuỗi; chuỗi không có biến trả nguyên. */
    public static String substitute(String text, UnaryOperator<String> lookup) {
        if (text == null || text.indexOf('{') < 0) {
            return text;
        }
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int open = text.indexOf('{', i);
            int close = open < 0 ? -1 : text.indexOf('}', open);
            if (open < 0 || close < 0) {
                out.append(text, i, text.length());
                break;
            }
            out.append(text, i, open);
            String[] parts = text.substring(open + 1, close).split("\\|", -1);
            String fallback = parts.length > 1 ? parts[1] : "";
            boolean lower = parts.length > 2 && "lower".equals(parts[2]);
            String named = lookup == null ? null : lookup.apply(parts[0]);
            if (named == null || named.isBlank()) {
                out.append(fallback);
            } else {
                out.append(lower ? named.trim().toLowerCase(Locale.ROOT) : named.trim());
            }
            i = close + 1;
        }
        return out.toString();
    }

    // ------------------------------------------------------------------------------------------------ dựng nhanh

    private static InputColumn building() {
        return new InputColumn(COL_BUILDING, "Mã Kho", ColumnType.WAREHOUSE_CODE, true, 0);
    }

    private static InputColumn lot() {
        return new InputColumn(COL_LOT, "Mã ngăn/lô", ColumnType.LOT_CODE, true, 0);
    }

    private static InputColumn num(String columnCode, String label) {
        return new InputColumn(columnCode, label, ColumnType.NUMBER, false, 0);
    }

    private static InputColumn text(String columnCode, String label, int maxLength) {
        return new InputColumn(columnCode, label, ColumnType.TEXT, false, maxLength);
    }

    private static InputColumn codeColumn(String columnCode, String label, boolean required) {
        return new InputColumn(columnCode, label, ColumnType.CODE, required, 0);
    }

    private static InputColumn date(String label) {
        return new InputColumn(COL_CHECK_DATE, label, ColumnType.DATE, false, 0);
    }

    private static InputColumn note() {
        return new InputColumn(COL_NOTE, "Ghi chú", ColumnType.TEXT, false, 1000);
    }

    private static HeaderCell cell(String label, int colSpan, int rowSpan, String key) {
        return new HeaderCell(label, colSpan, rowSpan, key);
    }

    private static HeaderCell group(String label, int colSpan) {
        return new HeaderCell(label, colSpan, 1, null);
    }

    private static TableColumn text(String key) {
        return new TableColumn(key, Kind.TEXT, null, false, null);
    }

    private static TableColumn number(String key, Integer decimals) {
        return new TableColumn(key, Kind.NUMBER, decimals, false, null);
    }

    private static TableColumn center(String key) {
        return new TableColumn(key, Kind.CENTER, null, false, null);
    }

    private static TableColumn dateColumn(String key) {
        return new TableColumn(key, Kind.DATE, null, false, null);
    }

    // ------------------------------------------------------------------------------------------------ 3 mẫu

    /** Gạo (Lương thực › Gạo tẻ) — sheet "Gạo", 14 cột A→N, tiêu đề 3 tầng. */
    public static final QualityMonthlyTemplate GAO = new QualityMonthlyTemplate(
            "GAO", "Gạo", "Gạo", "Mau-import-ket-qua-kiem-tra-gao.xlsx", List.of("Gạo tẻ"), UNIT_TON,
            List.of(building(), lot(),
                    num("QTY_N2", "BQ N2"), num("QTY_AST", "BQ AST"), num("N2_CONC", "Nồng độ N2 (%)"),
                    text("NEG_PRESSURE", "Áp suất âm", 100), num("MOISTURE", "Độ ẩm (%)"), num("YELLOW_GRAIN", "Hạt vàng"),
                    codeColumn("COLOR_TASTE_CODE", "Mã Màu sắc, mùi vị", true),
                    codeColumn("MOLD_CODE", "Mã Tình trạng nấm mốc", true),
                    num("LIVE_INSECT", "Côn trùng sống (con/kg)"), codeColumn(COL_CONCLUSION, "Kết luận", false),
                    date("Thời điểm kiểm tra"), note()),
            List.of(
                    java.util.Arrays.asList("Mã Kho", "Mã ngăn/lô", "Lượng (tấn)", null, "Chỉ số của lô gạo", null, null, null,
                            null, null, null, "Kết luận" + KL, "Thời điểm kiểm tra", "Ghi chú"),
                    java.util.Arrays.asList(null, null, "BQ N2", "BQ AST", "Nồng độ N2 (%)", "Áp suất âm", "Độ ẩm (%)",
                            "Hạt vàng", "Cảm quan", null, null, null, null, null),
                    java.util.Arrays.asList(null, null, null, null, null, null, null, null, "Mã Màu sắc, mùi vị" + KL,
                            "Mã Tình trạng nấm mốc" + KL, "Côn trùng sống (con/kg)", null, null, null)),
            List.of("A1:A3", "B1:B3", "C1:D1", "C2:C3", "D2:D3", "E1:K1", "E2:E3", "F2:F3", "G2:G3", "H2:H3", "I2:K2",
                    "L1:L3", "M1:M3", "N1:N3"),
            List.of(16, 26, 10, 9, 11, 10, 9, 8, 22, 22, 13, 22, 14, 20), List.of(22, 22, 95, 22),
            List.of("left", "left", "right", "right", "right", "center", "right", "right", "center", "center", "right",
                    "center", "center", "left"),
            List.of(
                    List.of(cell("Chi cục", 1, 3, "chiCuc"), cell("Điểm kho", 1, 3, "diemKho"), cell("Kho", 1, 3, "tenKho"),
                            cell("Ngăn/lô", 1, 3, "tenNganLo"), cell("Tên hàng", 1, 3, "tenHang"),
                            group("Tổng số lượng bảo quản (tấn)", 3), group("Lượng (tấn)", 2),
                            group("Chỉ số của lô gạo", 7), cell("Kết luận", 1, 3, "CONCLUSION_CODE_NAME"),
                            cell("Thời điểm kiểm tra", 1, 3, "CHECK_DATE"), group("Lượng xuất trong kỳ", 2),
                            cell("Ghi chú", 1, 3, "NOTE"), cell("Người import", 1, 3, "nguoiImport"),
                            cell("Ngày import", 1, 3, "ngayImport")),
                    List.of(cell("Tổng", 1, 2, "tong"), cell("An toàn", 1, 2, "anToan"),
                            cell("Không an toàn", 1, 2, "khongAnToan"), cell("BQ N2", 1, 2, "QTY_N2"),
                            cell("BQ AST", 1, 2, "QTY_AST"), cell("Nồng độ N2 (%)", 1, 2, "N2_CONC"),
                            cell("Áp suất âm", 1, 2, "NEG_PRESSURE"), cell("Độ ẩm (%)", 1, 2, "MOISTURE"),
                            cell("Hạt vàng", 1, 2, "YELLOW_GRAIN"), group("Cảm quan", 3),
                            cell("Ngày xuất", 1, 2, "ngayXuat"), cell("Lượng xuất (tấn)", 1, 2, "luongXuat")),
                    List.of(cell("Màu sắc, mùi vị", 1, 1, "COLOR_TASTE_CODE_NAME"),
                            cell("Tình trạng nấm mốc", 1, 1, "MOLD_CODE_NAME"),
                            cell("Côn trùng sống (con/kg)", 1, 1, "LIVE_INSECT"))),
            List.of(text("chiCuc"), text("diemKho"), text("tenKho"),
                    new TableColumn("tenNganLo", Kind.TEXT, null, false, "maNganLo"), text("tenHang"),
                    number("tong", 2), number("anToan", 2), new TableColumn("khongAnToan", Kind.NUMBER, 2, true, null),
                    number("QTY_N2", 2), number("QTY_AST", 2), number("N2_CONC", 1), text("NEG_PRESSURE"),
                    number("MOISTURE", 1), number("YELLOW_GRAIN", 2), text("COLOR_TASTE_CODE_NAME"),
                    text("MOLD_CODE_NAME"), number("LIVE_INSECT", null), text("CONCLUSION_CODE_NAME"),
                    dateColumn("CHECK_DATE"), center("ngayXuat"), number("luongXuat", 2), text("NOTE"), text("nguoiImport"),
                    center("ngayImport")),
            List.of(5, 22, 22, 10, 30, 14, 10, 10, 10, 10, 9, 9, 9, 9, 8, 14, 12, 11, 16, 12, 14, 11, 18, 16, 18),
            List.of("QTY_N2", "QTY_AST"), List.of("COLOR_TASTE_CODE", "MOLD_CODE"), "LIVE_INSECT",
            "Cột I, J, L sheet Gạo");

    /** Thóc (Lương thực › Thóc tẻ) — sheet "Thóc", 18 cột A→R, tiêu đề 3 tầng. */
    public static final QualityMonthlyTemplate THOC = new QualityMonthlyTemplate(
            "THOC", "Thóc", "Thóc", "Mau-import-ket-qua-kiem-tra-thoc.xlsx", List.of("Thóc tẻ"), UNIT_TON,
            List.of(building(), lot(),
                    num("QTY_AST_BULK", "BQ AST - " + DOT), num("QTY_AST_BAG", "BQ AST - " + BAG),
                    num("QTY_N2_BULK", "BQ N2 - " + DOT), num("QTY_N2_BAG", "BQ N2 - " + BAG),
                    num("N2_CONC", "Nồng độ khí N2 (%)"), num("GRAIN_TEMP", "Nhiệt độ khối hạt (°C)"),
                    num("MOISTURE", "Độ ẩm (%)"), num("YELLOW_GRAIN", "Hạt vàng (%)"),
                    codeColumn("COLOR_TASTE_CODE", "Mã Màu sắc, mùi", true),
                    codeColumn("MOLD_CODE", "Mã Tình trạng nấm mốc", true),
                    num("LIVE_INSECT", "Côn trùng sống (con/kg)"), num("FUMIGATION_QTY", "Diệt trùng - Lượng (tấn)"),
                    text("FUMIGANT", "Loại thuốc, nồng độ sử dụng", 100), codeColumn(COL_CONCLUSION, "Kết luận", false),
                    date("Thời điểm kiểm tra"), note()),
            List.of(
                    java.util.Arrays.asList("Mã Kho", "Mã ngăn/lô", "Lượng (tấn)", null, null, null, "Chỉ số của ngăn (lô)",
                            null, null, null, null, null, null, "Diệt trùng", null, "Kết luận" + KL, "Thời điểm kiểm tra",
                            "Ghi chú"),
                    java.util.Arrays.asList(null, null, "BQ AST", null, "BQ N2", null, "Nồng độ khí N2 (%)",
                            "Nhiệt độ khối hạt (°C)", "Độ ẩm (%)", "Hạt vàng (%)", "Cảm quan", null,
                            "Côn trùng sống (con/kg)", "Lượng (tấn)", "Loại thuốc, nồng độ sử dụng", null, null, null),
                    java.util.Arrays.asList(null, null, DOT, BAG, DOT, BAG, null, null, null, null,
                            "Mã Màu sắc, mùi" + KL, "Mã Tình trạng nấm mốc" + KL, null, null, null, null, null, null)),
            List.of("A1:A3", "B1:B3", "C1:F1", "C2:D2", "E2:F2", "G1:M1", "G2:G3", "H2:H3", "I2:I3", "J2:J3", "K2:L2",
                    "M2:M3", "N1:O1", "N2:N3", "O2:O3", "P1:P3", "Q1:Q3", "R1:R3"),
            List.of(16, 26, 9, 9, 9, 9, 10, 10, 9, 9, 22, 22, 11, 9, 18, 22, 14, 20), List.of(22, 30, 95, 22),
            List.of("left", "left", "right", "right", "right", "right", "right", "right", "right", "right", "center",
                    "center", "right", "right", "left", "center", "center", "left"),
            List.of(
                    List.of(cell("Chi cục", 1, 3, "chiCuc"), cell("Điểm kho", 1, 3, "diemKho"), cell("Kho", 1, 3, "tenKho"),
                            cell("Ngăn/lô", 1, 3, "tenNganLo"), cell("Tên hàng", 1, 3, "tenHang"),
                            group("Tổng số lượng bảo quản (tấn)", 3), group("Lượng (tấn)", 4),
                            group("Chỉ số của ngăn (lô)", 7), group("Diệt trùng", 2),
                            cell("Kết luận", 1, 3, "CONCLUSION_CODE_NAME"),
                            cell("Thời điểm kiểm tra", 1, 3, "CHECK_DATE"), group("Lượng xuất trong kỳ", 2),
                            cell("Ghi chú", 1, 3, "NOTE"), cell("Người import", 1, 3, "nguoiImport"),
                            cell("Ngày import", 1, 3, "ngayImport")),
                    List.of(cell("Tổng", 1, 2, "tong"), cell("An toàn", 1, 2, "anToan"),
                            cell("Không an toàn", 1, 2, "khongAnToan"), group("BQ AST", 2), group("BQ N2", 2),
                            cell("Nồng độ khí N2 (%)", 1, 2, "N2_CONC"), cell("Nhiệt độ khối hạt (°C)", 1, 2, "GRAIN_TEMP"),
                            cell("Độ ẩm (%)", 1, 2, "MOISTURE"), cell("Hạt vàng (%)", 1, 2, "YELLOW_GRAIN"),
                            group("Cảm quan", 2), cell("Côn trùng sống (con/kg)", 1, 2, "LIVE_INSECT"),
                            cell("Lượng (tấn)", 1, 2, "FUMIGATION_QTY"),
                            cell("Loại thuốc, nồng độ sử dụng", 1, 2, "FUMIGANT"), cell("Ngày xuất", 1, 2, "ngayXuat"),
                            cell("Lượng xuất kho (tấn)", 1, 2, "luongXuat")),
                    List.of(cell(DOT, 1, 1, "QTY_AST_BULK"), cell(BAG, 1, 1, "QTY_AST_BAG"),
                            cell(DOT, 1, 1, "QTY_N2_BULK"), cell(BAG, 1, 1, "QTY_N2_BAG"),
                            cell("Màu sắc, mùi", 1, 1, "COLOR_TASTE_CODE_NAME"),
                            cell("Tình trạng nấm mốc", 1, 1, "MOLD_CODE_NAME"))),
            List.of(text("chiCuc"), text("diemKho"), text("tenKho"),
                    new TableColumn("tenNganLo", Kind.TEXT, null, false, "maNganLo"), text("tenHang"),
                    number("tong", 2), number("anToan", 2), new TableColumn("khongAnToan", Kind.NUMBER, 2, true, null),
                    number("QTY_AST_BULK", 2), number("QTY_AST_BAG", 2), number("QTY_N2_BULK", 2), number("QTY_N2_BAG", 2),
                    number("N2_CONC", 1), number("GRAIN_TEMP", 1), number("MOISTURE", 1), number("YELLOW_GRAIN", 2),
                    text("COLOR_TASTE_CODE_NAME"), text("MOLD_CODE_NAME"), number("LIVE_INSECT", null),
                    number("FUMIGATION_QTY", 2), text("FUMIGANT"), text("CONCLUSION_CODE_NAME"), dateColumn("CHECK_DATE"),
                    center("ngayXuat"), number("luongXuat", 2), text("NOTE"), text("nguoiImport"), center("ngayImport")),
            List.of(5, 22, 22, 10, 30, 30, 10, 10, 10, 9, 9, 9, 9, 10, 10, 9, 9, 14, 12, 11, 10, 18, 16, 12, 14, 11, 18,
                    16, 18),
            List.of("QTY_AST_BULK", "QTY_AST_BAG", "QTY_N2_BULK", "QTY_N2_BAG"), List.of("COLOR_TASTE_CODE", "MOLD_CODE"),
            "LIVE_INSECT", "Cột K, L, P sheet Thóc");

    /** Muối (Muối trắng › Muối ăn) — sheet "Muối", 9 cột A→I, tiêu đề 2 tầng. */
    public static final QualityMonthlyTemplate MUOI = new QualityMonthlyTemplate(
            "MUOI", "Muối", "Muối", "Mau-import-ket-qua-kiem-tra-muoi.xlsx", List.of("Muối ăn"), UNIT_TON,
            List.of(building(), lot(), num("QTY", "Lượng (tấn)"),
                    codeColumn("COLOR_CODE", "Mã Màu sắc", true), codeColumn("TASTE_CODE", "Mã Mùi vị", true),
                    codeColumn("APPEARANCE_CODE", "Mã Dạng bên ngoài và cỡ hạt", true),
                    codeColumn(COL_CONCLUSION, "Kết luận", false), date("Thời điểm xác định"), note()),
            List.of(
                    java.util.Arrays.asList("Mã Kho", "Mã ngăn/lô", "Lượng (tấn)", "Chỉ tiêu cảm quan", null, null,
                            "Kết luận" + KL, "Thời điểm xác định", "Ghi chú"),
                    java.util.Arrays.asList(null, null, null, "Mã Màu sắc" + KL, "Mã Mùi vị" + KL,
                            "Mã Dạng bên ngoài và cỡ hạt" + KL, null, null, null)),
            List.of("A1:A2", "B1:B2", "C1:C2", "D1:F1", "G1:G2", "H1:H2", "I1:I2"),
            List.of(16, 26, 12, 22, 22, 24, 22, 14, 22), List.of(22, 95, 22),
            List.of("left", "left", "right", "center", "center", "center", "center", "center", "left"),
            List.of(
                    List.of(cell("Chi cục", 1, 2, "chiCuc"), cell("Điểm kho", 1, 2, "diemKho"), cell("Kho", 1, 2, "tenKho"),
                            cell("Ngăn/lô", 1, 2, "tenNganLo"), cell("Tên hàng", 1, 2, "tenHang"),
                            group("Tổng số (tấn)", 3), group("Chỉ tiêu cảm quan", 3),
                            cell("Kết luận", 1, 2, "CONCLUSION_CODE_NAME"),
                            cell("Thời điểm xác định", 1, 2, "CHECK_DATE"), group("Lượng xuất trong kỳ", 2),
                            cell("Ghi chú", 1, 2, "NOTE"), cell("Người import", 1, 2, "nguoiImport"),
                            cell("Ngày import", 1, 2, "ngayImport")),
                    List.of(cell("Tổng", 1, 1, "tong"), cell("An toàn", 1, 1, "anToan"),
                            cell("Không an toàn", 1, 1, "khongAnToan"), cell("Màu sắc", 1, 1, "COLOR_CODE_NAME"),
                            cell("Mùi vị", 1, 1, "TASTE_CODE_NAME"),
                            cell("Dạng bên ngoài và cỡ hạt", 1, 1, "APPEARANCE_CODE_NAME"),
                            cell("Ngày xuất", 1, 1, "ngayXuat"), cell("Lượng xuất (tấn)", 1, 1, "luongXuat"))),
            List.of(text("chiCuc"), text("diemKho"), text("tenKho"),
                    new TableColumn("tenNganLo", Kind.TEXT, null, false, "maNganLo"), text("tenHang"),
                    number("tong", 3), number("anToan", 3), new TableColumn("khongAnToan", Kind.NUMBER, 3, true, null),
                    text("COLOR_CODE_NAME"), text("TASTE_CODE_NAME"), text("APPEARANCE_CODE_NAME"),
                    text("CONCLUSION_CODE_NAME"), dateColumn("CHECK_DATE"), center("ngayXuat"), number("luongXuat", 3),
                    text("NOTE"), text("nguoiImport"), center("ngayImport")),
            List.of(5, 22, 22, 10, 22, 30, 12, 12, 12, 12, 24, 22, 16, 14, 14, 12, 22, 16, 18),
            List.of("QTY"), List.of("COLOR_CODE", "TASTE_CODE", "APPEARANCE_CODE"), null, "Cột D, E, F, G sheet Muối");

    /** Mọi mẫu đã khai — thứ tự hiện ở cây. */
    public static final List<QualityMonthlyTemplate> ALL = List.of(GAO, THOC, MUOI);
}
