package com.fis.configengine.service;

import com.fis.configengine.dto.DocSerialDto;
import com.fis.configengine.dto.DocSerialImportResultDto;
import com.fis.configengine.model.request.DocSerialRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Serial tồn kho cho màn Xuất hàng theo serial ({@code xuat-hang-theo-serial.md}): danh sách serial để tick và kiểm tra file
 * Excel nhập serial. CHỈ ĐỌC — việc ghi serial đi theo lưới của chứng từ khi người dùng bấm Lưu, và chưa trừ tồn kho
 * (mốc trừ tồn đang chờ BA chốt, database-design.md §3b câu 19).
 *
 * <p>Serial "còn trong kho" = dòng {@code STOCK_INVENTORY_DETAIL} có {@code SERIAL_NO}, KHÔNG đang đi bảo hành / sửa
 * chữa ({@code GOODS_CONDITION <> 'OUT_FOR_SERVICE'}) và không bị phiếu KHÁC giữ ({@code STOCK_MOVEMENT} đang
 * {@code HOLD}). Không dùng {@code EXPORT_VOUCHER_NO}: xuất thường xoá hẳn dòng, còn hàng bảo hành về kho vẫn GIỮ số
 * phiếu xuất của lần đi gần nhất (database-design.md §STOCK_INVENTORY_DETAIL) — lọc theo cột đó là hàng đã về không
 * bao giờ xuất lại được (sửa 14/10, cùng quy tắc với StockPostingServiceImpl và màn Tra cứu hàng tồn kho). Vị trí kho
 * của phiếu là một nút của cây {@code WAREHOUSE}; serial thuộc phiếu khi kho của nó nằm trong nhánh của nút đó.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocGridSerialService {

    /** Số serial tối đa một lần liệt kê. */
    static final int MAX_LIST = 2000;
    /** Số lỗi tối đa hiện trong hộp lỗi — còn lại gộp thành một dòng. */
    static final int MAX_ISSUES = 20;
    private static final int IN_CHUNK = 500;
    private static final String SERIAL_FIELD = "SERIAL_NO";
    /**
     * Điều kiện "serial còn trong kho, xuất được" — xem Javadoc lớp. {@code :self} = phiếu đang mở (serial do chính nó
     * giữ vẫn hiện); -1 khi không có.
     */
    static final String IN_STOCK = "d.SERIAL_NO IS NOT NULL"
            + " AND COALESCE(d.GOODS_CONDITION, 'NORMAL') <> 'OUT_FOR_SERVICE'"
            + " AND NOT EXISTS (SELECT 1 FROM STOCK_MOVEMENT_DETAIL md"
            + " JOIN STOCK_MOVEMENT m ON m.MOVEMENT_ID = md.MOVEMENT_ID"
            + " WHERE md.STOCK_INVENTORY_DETAIL_ID = d.STOCK_INVENTORY_DETAIL_ID"
            + " AND m.MOVEMENT_STATUS = 'HOLD' AND m.VOUCHER_ID <> :self)";
    private static final int COL_SERIAL = 0;
    private static final int COL_GOODS = 1;
    private static final int COL_COMPARTMENT = 2;
    private static final int COL_LOT = 3;
    private static final String[] TEMPLATE_HEADERS = {"Số serial", "Mã hàng hóa", "Mã ngăn kho", "Mã lô kho"};

    private final MessageHelper messageHelper;

    @PersistenceContext
    private EntityManager entityManager;

    /** Một nút của cây kho, đủ để đi ngược lên cha và nhận ra ngăn / lô. */
    record Wh(Long id, String code, String level, Long parentId) {
    }

    /** Serial còn trong kho thuộc vị trí và mặt hàng của phiếu; serial đã dùng ở phiếu khác kèm số phiếu đó. */
    public List<DocSerialDto> listSerials(DocSerialRequest req) {
        Map<Long, Wh> tree = loadWarehouseTree();
        Set<Long> locations = req.getWarehouseId() == null ? null : descendantsOrSelf(tree, req.getWarehouseId());
        if (locations != null && locations.isEmpty()) {
            return List.of();
        }

        StringBuilder sql = new StringBuilder(
                "SELECT d.SERIAL_NO, g.GOODS_CODE, g.GOODS_NAME "
                        + "FROM STOCK_INVENTORY_DETAIL d "
                        + "JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID "
                        + "JOIN GOODS g ON g.GOODS_ID = i.GOODS_ID "
                        + "WHERE " + IN_STOCK);
        if (req.getGoodsId() != null) {
            sql.append(" AND i.GOODS_ID = :goodsId");
        }
        if (locations != null) {
            sql.append(" AND i.WAREHOUSE_ID IN (:locations)");
        }
        sql.append(" ORDER BY d.SERIAL_NO");
        var query = entityManager.createNativeQuery(sql.toString());
        query.setParameter("self", selfId(req));
        if (req.getGoodsId() != null) {
            query.setParameter("goodsId", req.getGoodsId());
        }
        if (locations != null) {
            query.setParameter("locations", locations);
        }
        query.setMaxResults(MAX_LIST);

        Map<String, String> used = usedElsewhere(req);
        List<DocSerialDto> result = new ArrayList<>();
        for (Object row : query.getResultList()) {
            Object[] c = (Object[]) row;
            String serial = String.valueOf(c[0]);
            result.add(DocSerialDto.builder()
                    .serialNo(serial)
                    .goodsCode(c[1] == null ? null : String.valueOf(c[1]))
                    .goodsName(c[2] == null ? null : String.valueOf(c[2]))
                    .usedBy(used.get(serial))
                    .build());
        }
        return result;
    }

    /** Đọc và kiểm tra file; hợp lệ thì trả các dòng, không thì ném lỗi gồm từng dòng sai (cả file bị chặn). */
    public DocSerialImportResultDto importSerials(DocSerialRequest req, MultipartFile file) {
        List<DocSerialImportValidator.Line> lines = readFile(file);
        if (lines.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docSerial.error.empty"));
        }

        Map<Long, Wh> tree = loadWarehouseTree();
        Set<Long> locations = req.getWarehouseId() == null ? null : descendantsOrSelf(tree, req.getWarehouseId());
        Map<String, DocSerialImportValidator.StockSerial> stock = loadStock(lines, tree, locations, selfId(req));
        Map<String, String> used = usedElsewhere(req);

        DocSerialImportValidator.Result result = DocSerialImportValidator.validate(lines, stock, used,
                new DocSerialImportValidator.Context(req.getGoodsId(), req.getRequired(), req.getVoucherNo()));
        if (!result.ok()) {
            throw new ValidationException(formatIssues(result, req));
        }
        return DocSerialImportResultDto.builder()
                .rows(lines.stream().map(l -> DocSerialImportResultDto.Row.builder()
                        .serialNo(l.serialNo())
                        .goodsCode(blankToNull(l.goodsCode()))
                        .compartmentCode(blankToNull(l.compartmentCode()))
                        .lotCode(blankToNull(l.lotCode()))
                        .build()).toList())
                .build();
    }

    /** Một dòng của file tải xuống serial đã lưu: đúng 4 cột của file mẫu. */
    public record ExportRow(String serialNo, String goodsCode, String compartmentCode, String lotCode) {
    }

    /**
     * Serial ĐÃ LƯU của một chứng từ Xuất hàng theo serial (lưới {@code SERIAL}) theo thứ tự dòng, kèm mã ngăn / lô suy từ kho
     * của dòng (nút lô của dòng; không có thì ngăn kho ở đầu phiếu). Chỉ đọc serial đã lưu — không đọc bảng đang tick.
     */
    public List<ExportRow> savedSerials(Long docHeaderId) {
        var query = entityManager.createNativeQuery(
                "SELECT ROW_NO, FIELD_KEY, VALUE FROM DOC_GRID_ATTR WHERE DOC_HEADER_ID = :id AND UPPER(GRID_KEY) = 'SERIAL' "
                        + "AND FIELD_KEY IN ('SERIAL_NO', 'GOODS_CODE', 'LOT_ID') ORDER BY ROW_NO");
        query.setParameter("id", docHeaderId);
        Map<Integer, Map<String, String>> byRow = new java.util.TreeMap<>();
        for (Object row : query.getResultList()) {
            Object[] c = (Object[]) row;
            byRow.computeIfAbsent(((Number) c[0]).intValue(), k -> new HashMap<>())
                    .put(String.valueOf(c[1]), c[2] == null ? null : String.valueOf(c[2]));
        }
        if (byRow.isEmpty()) {
            return List.of();
        }
        Map<Long, Wh> tree = loadWarehouseTree();
        Long headerCompartment = headerWarehouseId(docHeaderId);
        List<ExportRow> rows = new ArrayList<>();
        for (Map<String, String> r : byRow.values()) {
            String serial = r.get(SERIAL_FIELD);
            if (serial == null || serial.isBlank()) {
                continue;
            }
            Long lotId = parseId(r.get("LOT_ID"));
            Long whId = lotId != null ? lotId : headerCompartment;
            rows.add(new ExportRow(serial.trim(), blankToNull(r.get("GOODS_CODE")),
                    codeAtLevel(tree, whId, "COMPARTMENT"), lotId == null ? null : codeAtLevel(tree, lotId, "LOT")));
        }
        return rows;
    }

    /** Ngăn kho ghi ở đầu phiếu (ô {@code COMPARTMENT_ID}); null khi không có / không phải số. */
    private Long headerWarehouseId(Long docHeaderId) {
        var query = entityManager.createNativeQuery(
                "SELECT VALUE FROM DOC_ATTR WHERE DOC_HEADER_ID = :id AND FIELD_KEY = 'COMPARTMENT_ID'");
        query.setParameter("id", docHeaderId);
        List<?> values = query.getResultList();
        if (values.isEmpty()) {
            return null;
        }
        Object value = values.get(0);
        return parseId(value == null ? null : String.valueOf(value));
    }

    private static Long parseId(String value) {
        try {
            return value == null || value.isBlank() ? null : Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** File {@code serial-{số phiếu serial}.xlsx}: tiêu đề + mỗi serial một dòng, 4 cột như file mẫu nhập. */
    public byte[] exportFile(List<ExportRow> rows) {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Serial");
            Row header = sheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                header.createCell(i).setCellValue(TEMPLATE_HEADERS[i]);
                sheet.setColumnWidth(i, 6000);
            }
            int rowNo = 1;
            for (ExportRow r : rows) {
                Row row = sheet.createRow(rowNo++);
                row.createCell(COL_SERIAL).setCellValue(r.serialNo());
                row.createCell(COL_GOODS).setCellValue(r.goodsCode() == null ? "" : r.goodsCode());
                row.createCell(COL_COMPARTMENT).setCellValue(r.compartmentCode() == null ? "" : r.compartmentCode());
                row.createCell(COL_LOT).setCellValue(r.lotCode() == null ? "" : r.lotCode());
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được file serial", e);
        }
    }

    /** File mẫu {@code mau-nhap-serial.xlsx}: một dòng tiêu đề đúng 4 cột. */
    public byte[] template() {
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Serial");
            Row header = sheet.createRow(0);
            for (int i = 0; i < TEMPLATE_HEADERS.length; i++) {
                header.createCell(i).setCellValue(TEMPLATE_HEADERS[i]);
                sheet.setColumnWidth(i, 6000);
            }
            wb.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Không tạo được file mẫu serial", e);
        }
    }

    // ── Đọc file ────────────────────────────────────────────────────────────────

    private List<DocSerialImportValidator.Line> readFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.required"));
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase(Locale.ROOT);
        if (!(name.endsWith(".xlsx") || name.endsWith(".xls"))) {
            throw new ValidationException(messageHelper.getMessage("docSerial.error.fileType"));
        }
        if (file.getSize() > DocGridImportService.MAX_BYTES) {
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.tooLarge",
                    DocGridImportService.MAX_BYTES / (1024 * 1024)));
        }
        try (InputStream in = file.getInputStream(); Workbook wb = WorkbookFactory.create(in)) {
            Sheet sheet = wb.getSheetAt(0);
            FormulaEvaluator evaluator = wb.getCreationHelper().createFormulaEvaluator();
            return readLines(sheet, evaluator);
        } catch (IOException | RuntimeException e) {
            if (e instanceof ValidationException ve) {
                throw ve;
            }
            log.warn("Không đọc được tệp Excel serial: {}", e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docGridImport.file.unreadable"));
        }
    }

    private List<DocSerialImportValidator.Line> readLines(Sheet sheet, FormulaEvaluator evaluator) {
        int headerNo = findHeaderRowNo(sheet);
        if (headerNo < 0) {
            return List.of();
        }
        int[] cols = resolveColumns(sheet.getRow(headerNo), evaluator);
        if (cols[COL_SERIAL] < 0) {
            throw new ValidationException(messageHelper.getMessage("docSerial.error.noSerialColumn"));
        }
        List<DocSerialImportValidator.Line> lines = new ArrayList<>();
        for (int r = headerNo + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            String serial = row == null ? "" : DocGridImportService.cellText(row.getCell(cols[COL_SERIAL]), evaluator);
            if (serial.isBlank()) {
                continue;
            }
            if (lines.size() >= DocGridImportService.MAX_ROWS) {
                throw new ValidationException(messageHelper.getMessage("docGridImport.tooManyRows", DocGridImportService.MAX_ROWS));
            }
            lines.add(new DocSerialImportValidator.Line(serial,
                    optionalCellText(row, cols[COL_GOODS], evaluator),
                    optionalCellText(row, cols[COL_COMPARTMENT], evaluator),
                    optionalCellText(row, cols[COL_LOT], evaluator)));
        }
        return lines;
    }

    /** Số dòng của dòng tiêu đề (dòng đầu tiên có ô); -1 nếu sheet trống. */
    private static int findHeaderRowNo(Sheet sheet) {
        for (int r = sheet.getFirstRowNum(); r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row != null && row.getFirstCellNum() >= 0) {
                return r;
            }
        }
        return -1;
    }

    /** Chỉ số cột (hoặc -1 nếu thiếu) của serial / hàng hoá / ngăn kho / lô kho theo thứ tự {@code COL_*}. */
    private static int[] resolveColumns(Row header, FormulaEvaluator evaluator) {
        int[] cols = {-1, -1, -1, -1};
        for (int c = header.getFirstCellNum(); c >= 0 && c < header.getLastCellNum(); c++) {
            String title = DocGridImportService.normalize(DocGridImportService.cellText(header.getCell(c), evaluator));
            switch (title) {
                case "so serial", "serial" -> cols[COL_SERIAL] = c;
                case "ma hang hoa" -> cols[COL_GOODS] = c;
                case "ma ngan kho" -> cols[COL_COMPARTMENT] = c;
                case "ma lo kho" -> cols[COL_LOT] = c;
                default -> {
                    // Cột không nhận dạng được: bỏ qua
                }
            }
        }
        return cols;
    }

    private static String optionalCellText(Row row, int col, FormulaEvaluator evaluator) {
        return col < 0 || row == null ? null : DocGridImportService.cellText(row.getCell(col), evaluator);
    }

    // ── Dữ liệu kho ─────────────────────────────────────────────────────────────

    private Map<Long, Wh> loadWarehouseTree() {
        Map<Long, Wh> tree = new HashMap<>();
        for (Object row : entityManager.createNativeQuery("SELECT WAREHOUSE_ID, CODE, WH_LEVEL, PARENT_ID FROM WAREHOUSE").getResultList()) {
            Object[] c = (Object[]) row;
            Long id = ((Number) c[0]).longValue();
            tree.put(id, new Wh(id, c[1] == null ? null : String.valueOf(c[1]), c[2] == null ? null : String.valueOf(c[2]),
                    c[3] == null ? null : ((Number) c[3]).longValue()));
        }
        return tree;
    }

    /** Nút {@code rootId} và mọi nút con cháu. Rỗng nếu {@code rootId} không có trong cây. */
    static Set<Long> descendantsOrSelf(Map<Long, Wh> tree, Long rootId) {
        if (!tree.containsKey(rootId)) {
            return Set.of();
        }
        Map<Long, List<Long>> children = new HashMap<>();
        tree.values().forEach(w -> {
            if (w.parentId() != null) {
                children.computeIfAbsent(w.parentId(), k -> new ArrayList<>()).add(w.id());
            }
        });
        Set<Long> result = new HashSet<>();
        List<Long> stack = new ArrayList<>(List.of(rootId));
        while (!stack.isEmpty()) {
            Long id = stack.remove(stack.size() - 1);
            if (result.add(id)) {
                stack.addAll(children.getOrDefault(id, List.of()));
            }
        }
        return result;
    }

    /** Mã của nút gần nhất mang cấp {@code level} khi đi từ {@code startId} ngược lên gốc (chống vòng lặp cấu hình sai). */
    static String codeAtLevel(Map<Long, Wh> tree, Long startId, String level) {
        Long id = startId;
        for (int guard = 0; id != null && guard < 16; guard++) {
            Wh w = tree.get(id);
            if (w == null) {
                return null;
            }
            if (level.equalsIgnoreCase(w.level())) {
                return w.code();
            }
            id = w.parentId();
        }
        return null;
    }

    /** Phiếu đang mở — serial do chính nó giữ không tính là "bị giữ"; -1 khi chưa lưu. */
    private static Long selfId(DocSerialRequest req) {
        return req.getExcludeDocHeaderId() == null ? -1L : req.getExcludeDocHeaderId();
    }

    private Map<String, DocSerialImportValidator.StockSerial> loadStock(List<DocSerialImportValidator.Line> lines,
                                                                        Map<Long, Wh> tree, Set<Long> locations,
                                                                        Long self) {
        List<String> serials = lines.stream().map(DocSerialImportValidator.Line::serialNo).distinct().toList();
        Map<String, DocSerialImportValidator.StockSerial> stock = new LinkedHashMap<>();
        for (int from = 0; from < serials.size(); from += IN_CHUNK) {
            List<String> chunk = serials.subList(from, Math.min(from + IN_CHUNK, serials.size()));
            var query = entityManager.createNativeQuery(
                    "SELECT d.SERIAL_NO, i.GOODS_ID, g.GOODS_CODE, i.WAREHOUSE_ID "
                            + "FROM STOCK_INVENTORY_DETAIL d "
                            + "JOIN STOCK_INVENTORY i ON i.STOCK_INVENTORY_ID = d.STOCK_INVENTORY_ID "
                            + "JOIN GOODS g ON g.GOODS_ID = i.GOODS_ID "
                            + "WHERE " + IN_STOCK + " AND d.SERIAL_NO IN (:serials)");
            query.setParameter("serials", chunk);
            query.setParameter("self", self);
            for (Object row : query.getResultList()) {
                Object[] c = (Object[]) row;
                String serial = String.valueOf(c[0]);
                Long whId = c[3] == null ? null : ((Number) c[3]).longValue();
                stock.putIfAbsent(serial, new DocSerialImportValidator.StockSerial(serial,
                        c[1] == null ? null : ((Number) c[1]).longValue(),
                        c[2] == null ? null : String.valueOf(c[2]),
                        locations == null || (whId != null && locations.contains(whId)),
                        codeAtLevel(tree, whId, "COMPARTMENT"),
                        codeAtLevel(tree, whId, "LOT")));
            }
        }
        return stock;
    }

    /** Serial đã lưu ở lưới của chứng từ KHÁC cùng loại → số chứng từ đó. Đọc toàn bộ, bỏ qua phân quyền dữ liệu (kiểm toàn vẹn). */
    private Map<String, String> usedElsewhere(DocSerialRequest req) {
        if (req.getCode() == null || req.getGridKey() == null) {
            return Map.of();
        }
        return DataScopeContext.runUnscoped(() -> {
            StringBuilder sql = new StringBuilder(
                    "SELECT a.VALUE, h.DOC_NO FROM DOC_GRID_ATTR a "
                            + "JOIN DOC_HEADER h ON h.DOC_HEADER_ID = a.DOC_HEADER_ID "
                            + "WHERE UPPER(a.GRID_KEY) = :grid AND a.FIELD_KEY = :field AND h.DOC_TYPE_CODE = :code "
                            + "AND (h.STATUS IS NULL OR h.STATUS = 1) AND a.VALUE IS NOT NULL");
            if (req.getExcludeDocHeaderId() != null) {
                sql.append(" AND h.DOC_HEADER_ID <> :exclude");
            }
            var query = entityManager.createNativeQuery(sql.toString());
            query.setParameter("grid", req.getGridKey().trim().toUpperCase(Locale.ROOT));
            query.setParameter("field", SERIAL_FIELD);
            query.setParameter("code", req.getCode().trim());
            if (req.getExcludeDocHeaderId() != null) {
                query.setParameter("exclude", req.getExcludeDocHeaderId());
            }
            Map<String, String> used = new HashMap<>();
            for (Object row : query.getResultList()) {
                Object[] c = (Object[]) row;
                used.putIfAbsent(String.valueOf(c[0]), c[1] == null ? "" : String.valueOf(c[1]));
            }
            return used;
        });
    }

    // ── Thông báo ───────────────────────────────────────────────────────────────

    private String formatIssues(DocSerialImportValidator.Result result, DocSerialRequest req) {
        List<String> messages = new ArrayList<>();
        if (result.exceedCount() != null) {
            messages.add(messageHelper.getMessage("docSerial.error.exceed", result.exceedCount(),
                    req.getVoucherNo() == null ? "" : req.getVoucherNo(), req.getRequired()));
        }
        List<DocSerialImportValidator.Issue> issues = result.issues();
        for (int i = 0; i < Math.min(issues.size(), MAX_ISSUES); i++) {
            DocSerialImportValidator.Issue issue = issues.get(i);
            String reason = issue.arg() == null
                    ? messageHelper.getMessage(issue.reasonKey())
                    : messageHelper.getMessage(issue.reasonKey(), issue.arg());
            messages.add(issue.serialNo() + " (" + reason + ")");
        }
        if (issues.size() > MAX_ISSUES) {
            messages.add(messageHelper.getMessage("docSerial.error.more", issues.size() - MAX_ISSUES));
        }
        return messages.stream().collect(Collectors.joining("\n"));
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
