package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Luật lưu của "Nhập hàng vào kho" theo serial (NHVK — nhap-hang-vao-kho.md §Kiểm tra khi lưu):
 * <ul>
 *   <li><b>Số serial không trùng trên toàn hệ thống</b> (BA chốt vòng 6) — serial lô (kiểu 1), serial thiết bị (kiểu 2, 3)
 *   và serial bộ phận (kiểu 3): trong chính chứng từ (mọi lưới của kiểu đang chọn), ở chứng từ cùng loại khác (chỉ lưới
 *   của kiểu mà chứng từ đó đang chọn, bỏ chứng từ có Phiếu nhập kho đã hủy) và ở tồn kho (serial do phiếu nhập khác
 *   ghi). Câu báo nêu số serial và phiếu nhập kho đang giữ serial.</li>
 *   <li>Kiểu 3: dòng bộ phận phải thuộc một serial thiết bị có trong danh sách thiết bị (cột {@value #DEVICE_COL}).</li>
 * </ul>
 * Lưới / kiểu lấy từ cấu hình {@code DOC_EXECUTION_CONFIG.serial-progress} ({@link DocSerialProgress}). Kiểm tra toàn vẹn nên
 * đọc thẳng JDBC, ngoài phân quyền dữ liệu.
 */
@Component
@RequiredArgsConstructor
public class DocImportSerialRules {

    static final String SERIAL_COL = "SERIAL_NO";
    static final String DEVICE_COL = "DEVICE_SERIAL_NO";
    /** Oracle giới hạn 1000 phần tử trong IN. */
    private static final int CHUNK = 900;

    private static final String OTHER_DOCS_SQL = """
            SELECT g.DOC_HEADER_ID, g.GRID_KEY, TRIM(g.VALUE) SERIAL_NO, h.VOUCHER_NO,
                   (SELECT MAX(a.VALUE) FROM DOC_ATTR a WHERE a.DOC_HEADER_ID = h.DOC_HEADER_ID AND a.FIELD_KEY = :typeField) SERIAL_TYPE
              FROM DOC_GRID_ATTR g
              JOIN DOC_HEADER h ON h.DOC_HEADER_ID = g.DOC_HEADER_ID
             WHERE h.DOC_TYPE_CODE IN (:docTypes) AND h.STATUS = 1 AND h.DOC_HEADER_ID <> :self
               AND g.GRID_KEY IN (:grids) AND g.FIELD_KEY = 'SERIAL_NO' AND TRIM(g.VALUE) IN (:serials)
               AND NOT EXISTS (SELECT 1 FROM DOC_HEADER v WHERE v.DOC_NO = h.VOUCHER_NO AND v.DIRECTION = 'IMPORT'
                                 AND v.STATUS = 1 AND v.APPROVAL_STATUS IN (:released))""";

    private static final String VOUCHER_STATUS_SQL = """
            SELECT v.APPROVAL_STATUS FROM DOC_HEADER v
             WHERE v.DOC_NO = :voucher AND v.DIRECTION = 'IMPORT' AND v.STATUS = 1
             ORDER BY v.DOC_HEADER_ID DESC""";

    private static final String STOCK_SQL = """
            SELECT d.SERIAL_NO, d.IMPORT_VOUCHER_NO FROM STOCK_INVENTORY_DETAIL d
             WHERE d.SERIAL_NO IN (:serials) AND (d.IMPORT_VOUCHER_NO IS NULL OR d.IMPORT_VOUCHER_NO <> :voucher)
               AND (d.QTY IS NULL OR d.QTY > 0)""";

    private final DocSerialProgress progress;
    private final NamedParameterJdbcTemplate jdbc;
    private final MessageHelper messageHelper;

    /** Luật nhánh nhập bật theo AP_DOMAIN (khoá serial khi phiếu Đã duyệt); null khi dựng tay trong test = tắt. */
    private DocBranchKinds branchKinds;

    @Autowired(required = false)
    void setBranchKinds(DocBranchKinds branchKinds) {
        this.branchKinds = branchKinds;
    }

    /**
     * Lúc lưu: kiểm luật trên bản đã gộp ({@code merged*}) rồi trả {@code toSave} kèm số đã nhập serial + trạng thái
     * (DOC_ATTR) để cột / lọc Trạng thái của danh sách dùng được. Loại chứng từ khác: trả nguyên {@code toSave}.
     */
    public Map<String, String> onSave(String docTypeCode, Long selfId, String voucherNo, Map<String, String> mergedAttrs,
                                      Map<String, List<Map<String, String>>> mergedGrids, Map<String, String> toSave) {
        if (!progress.appliesTo(docTypeCode)) {
            return toSave;
        }
        requireVoucherNotApproved(voucherNo);
        validate(docTypeCode, selfId, voucherNo, mergedAttrs, mergedGrids);
        Map<String, String> computed = progress.withProgressAttrs(docTypeCode, voucherNo,
                mergedAttrs == null ? Map.of() : mergedAttrs, mergedGrids);
        Map<String, String> out = new java.util.LinkedHashMap<>(toSave == null ? Map.of() : toSave);
        for (String key : List.of(progress.enteredField(), progress.progressField())) {
            out.put(key, computed.get(key));
        }
        return out;
    }

    /** Phiếu nhập vừa xoá ⇒ chứng từ serial của nó xoá theo (vòng 8 Q18). */
    public void onVoucherDeleted(com.fis.configengine.entity.DocHeader voucher, String user) {
        progress.onVoucherDeleted(voucher, user);
    }

    /** Phiếu nhập vừa lưu ⇒ đổi Số lượng thực nhập thì serial của phiếu xoá theo (vòng 8 Q18). */
    public void onVoucherSaved(com.fis.configengine.entity.DocHeader voucher,
                               Map<String, List<Map<String, String>>> voucherGrids) {
        progress.onVoucherSaved(voucher, voucherGrids);
    }

    /**
     * Vòng 9 Q10 ({@code SERIAL_LOCK_AFTER_VOUCHER_APPROVED}, nhap-hang-vao-kho.md §Mục đích): serial nhập / sửa từ khi lập
     * Phiếu nhập kho đến khi phiếu Đã duyệt — sau đó chỉ xem (cả tạo mới).
     */
    private void requireVoucherNotApproved(String voucherNo) {
        if (voucherApproved(voucherNo)) {
            throw error("stock.serial.voucherApproved", voucherNo.trim());
        }
    }

    /**
     * Chứng từ serial ({@code docTypeCode}) theo phiếu {@code voucherNo} đã khoá vì phiếu Đã duyệt (luật bật) — form chỉ xem.
     * Loại chứng từ khác: false.
     */
    public boolean lockedByVoucher(String docTypeCode, String voucherNo) {
        return progress.appliesTo(docTypeCode) && voucherApproved(voucherNo);
    }

    private boolean voucherApproved(String voucherNo) {
        if (branchKinds == null || voucherNo == null || voucherNo.isBlank()
                || !branchKinds.on(DocBranchKinds.Rule.SERIAL_LOCK_AFTER_VOUCHER_APPROVED)) {
            return false;
        }
        List<String> statuses = jdbc.queryForList(VOUCHER_STATUS_SQL, Map.of("voucher", voucherNo.trim()), String.class);
        return !statuses.isEmpty() && AppConstants.ApprovalStatus.APPROVED.equals(statuses.getFirst());
    }

    /**
     * G-06 ({@code APPROVE_BLOCK_SERIAL_IN_PROGRESS}, hanx chốt 30/10): Phê duyệt phiếu {@code voucher} bị chặn khi chứng từ
     * serial trỏ về phiếu còn Đang nhập — phiếu Đã duyệt khoá serial (vòng 9 Q10), serial thiếu thì nhánh không Kết thúc được
     * (vòng 9 Q11). Gửi duyệt không kiểm. Phiếu không có chứng từ serial (Lương thực, Muối) không bị ảnh hưởng.
     */
    public void requireSerialCompleteForApproval(com.fis.configengine.entity.DocHeader voucher) {
        if (branchKinds == null || voucher == null) {
            return;
        }
        String no = voucher.getDocNo() == null ? "#" + voucher.getDocHeaderId() : voucher.getDocNo().trim();
        if (branchKinds.on(DocBranchKinds.Rule.APPROVE_BLOCK_SERIAL_IN_PROGRESS)) {
            List<String> open = progress.inProgressOfVoucher(voucher);
            if (!open.isEmpty()) {
                throw error("stock.serial.approveInProgress", no, String.valueOf(open.size()), String.join(", ", open));
            }
        }
        if (branchKinds.on(DocBranchKinds.Rule.APPROVE_BLOCK_SERIAL_MISSING) && requiresSerialDoc(voucher)
                && progress.docsOfVoucher(voucher).isEmpty()) {
            throw error("stock.serial.approveMissing", no);
        }
    }

    /**
     * Phiếu thuộc loại mà quy trình của nó khai phải có chứng từ serial (AP_DOMAIN {@code IMPORT_SERIAL_VOUCHER_DOC_TYPE} theo
     * {@code PROCESS_KEY}) — vd Phiếu nhập kho của quy trình nhập Vật tư; Lương thực / Muối không khai nên không ảnh hưởng.
     */
    private boolean requiresSerialDoc(com.fis.configengine.entity.DocHeader voucher) {
        String type = voucher.getDocTypeCode();
        return type != null && AppConstants.Direction.IMPORT.equals(voucher.getDirection())
                && branchKinds.serialVoucherDocTypes(voucher.getProcessKey()).stream()
                .anyMatch(t -> t.equalsIgnoreCase(type.trim()));
    }

    /** Phiếu nhập vừa hủy ⇒ chứng từ theo serial của nó chuyển Hủy theo phiếu. */
    public void onVoucherCancelled(com.fis.configengine.entity.DocHeader voucher) {
        progress.markVoucherCancelled(voucher);
    }

    /** Một serial trên chứng từ đang lưu: lưới + số dòng (1-based) để báo đúng chỗ. */
    private record Entry(String serial, String grid, int rowNo) {
    }

    /**
     * @param selfId   chứng từ đang sửa (null khi tạo mới)
     * @param attrs    giá trị đầu form ĐÃ gộp với bản lưu (cần kiểu serial)
     * @param grids    lưới ĐÃ gộp với bản lưu
     */
    public void validate(String docTypeCode, Long selfId, String voucherNo, Map<String, String> attrs,
                         Map<String, List<Map<String, String>>> grids) {
        if (!progress.appliesTo(docTypeCode) || grids == null) {
            return;
        }
        String serialType = attrs == null ? null : attrs.get(progress.typeField());
        List<Entry> entries = entries(grids, progress.serialGrids(serialType));
        requireNotOverVoucher(attrs, grids, serialType);
        requireDistinct(entries);
        requirePartsBelongToDevices(grids, serialType);
        if (entries.isEmpty()) {
            return;
        }
        List<String> serials = entries.stream().map(Entry::serial).distinct().toList();
        requireFreeInOtherDocs(serials, selfId);
        requireFreeInStock(serials, voucherNo);
    }

    private static List<Entry> entries(Map<String, List<Map<String, String>>> grids, List<String> gridKeys) {
        List<Entry> out = new ArrayList<>();
        for (String gridKey : gridKeys) {
            List<Map<String, String>> rows = rowsOf(grids, gridKey);
            for (int i = 0; i < rows.size(); i++) {
                String serial = cell(rows.get(i), SERIAL_COL);
                if (serial != null) {
                    out.add(new Entry(serial, gridKey, i + 1));
                }
            }
        }
        return out;
    }

    /**
     * Vòng 8 Q17: tổng số lượng serial không vượt Số lượng thực nhập của phiếu — thiếu thì lưu dở (Đang nhập), vượt thì báo
     * cả hai số và không cho lưu. Chưa biết Số lượng thực nhập thì không kiểm (REQUIRED lo).
     */
    private void requireNotOverVoucher(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids,
                                       String serialType) {
        BigDecimal expected = progress.expectedQty(attrs);
        BigDecimal entered = progress.enteredQty(grids, serialType);
        if (expected != null && entered.compareTo(expected) > 0) {
            throw error("stock.serial.overVoucher", entered.stripTrailingZeros().toPlainString(),
                    expected.stripTrailingZeros().toPlainString());
        }
    }

    private void requireDistinct(List<Entry> entries) {
        Set<String> seen = new HashSet<>();
        for (Entry e : entries) {
            if (!seen.add(e.serial())) {
                throw error("stock.serial.duplicateInList", e.serial());
            }
        }
    }

    /** Kiểu có lưới bộ phận: cột serial thiết bị của dòng bộ phận phải có trong lưới thiết bị. */
    private void requirePartsBelongToDevices(Map<String, List<Map<String, String>>> grids, String serialType) {
        List<String> all = progress.serialGrids(serialType);
        Set<String> counted = progress.countedGrids(serialType);
        Set<String> devices = new HashSet<>();
        counted.forEach(g -> rowsOf(grids, g).forEach(r -> {
            String s = cell(r, SERIAL_COL);
            if (s != null) {
                devices.add(s);
            }
        }));
        for (String partGrid : all) {
            if (!counted.contains(partGrid)) {
                requireRowsHaveDevice(rowsOf(grids, partGrid), devices);
            }
        }
    }

    private void requireRowsHaveDevice(List<Map<String, String>> rows, Set<String> devices) {
        for (int i = 0; i < rows.size(); i++) {
            String device = cell(rows.get(i), DEVICE_COL);
            if (cell(rows.get(i), SERIAL_COL) != null && (device == null || !devices.contains(device))) {
                throw error("stock.serial.partWithoutDevice", i + 1, device == null ? "" : device);
            }
        }
    }

    private void requireFreeInOtherDocs(List<String> serials, Long selfId) {
        Set<String> grids = progress.allSerialGrids();
        for (List<String> chunk : chunks(serials)) {
            Map<String, Object> p = new HashMap<>();
            p.put("typeField", progress.typeField());
            p.put("docTypes", progress.docTypeCodes());
            p.put("self", selfId == null ? -1L : selfId);
            p.put("grids", grids);
            p.put("serials", chunk);
            // Phiếu Đã hủy / Từ chối giải phóng serial (vòng 9 Q9); phiếu Đã duyệt: serial đã gắn vào tồn — kiểm ở tồn kho,
            // serial đã xuất nhập lại được (vòng 8 Q27)
            p.put("released", List.of(AppConstants.ApprovalStatus.CANCELLED, AppConstants.ApprovalStatus.REJECTED,
                    AppConstants.ApprovalStatus.APPROVED));
            List<Map<String, Object>> rows = jdbc.queryForList(OTHER_DOCS_SQL, p);
            for (Map<String, Object> row : rows) {
                String type = str(row.get("SERIAL_TYPE"));
                String grid = str(row.get("GRID_KEY"));
                // Chứng từ kia đổi kiểu serial: dòng cũ ở lưới kiểu khác không còn hiệu lực
                if (grid != null && progress.serialGrids(type).contains(grid.toUpperCase(Locale.ROOT))) {
                    throw error("stock.serial.heldByVoucher", str(row.get(SERIAL_COL)),
                            nvl(str(row.get("VOUCHER_NO"))));
                }
            }
        }
    }

    private void requireFreeInStock(List<String> serials, String voucherNo) {
        for (List<String> chunk : chunks(serials)) {
            List<Map<String, Object>> rows = jdbc.queryForList(STOCK_SQL,
                    Map.of("serials", chunk, "voucher", voucherNo == null ? "" : voucherNo.trim()));
            if (!rows.isEmpty()) {
                Map<String, Object> row = rows.getFirst();
                throw error("stock.serial.heldByVoucher", str(row.get(SERIAL_COL)),
                        nvl(str(row.get("IMPORT_VOUCHER_NO"))));
            }
        }
    }

    private static List<Map<String, String>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKey) {
        for (Map.Entry<String, List<Map<String, String>>> e : grids.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(gridKey) && e.getValue() != null) {
                return e.getValue();
            }
        }
        return List.of();
    }

    private static String cell(Map<String, String> row, String key) {
        if (row == null) {
            return null;
        }
        for (Map.Entry<String, String> c : row.entrySet()) {
            if (key.equalsIgnoreCase(c.getKey())) {
                return c.getValue() == null || c.getValue().isBlank() ? null : c.getValue().trim();
            }
        }
        return null;
    }

    private static List<List<String>> chunks(List<String> values) {
        List<List<String>> out = new ArrayList<>();
        for (int i = 0; i < values.size(); i += CHUNK) {
            out.add(values.subList(i, Math.min(values.size(), i + CHUNK)));
        }
        return out;
    }

    private static String str(Object v) {
        return v == null ? null : String.valueOf(v);
    }

    private static String nvl(String v) {
        return v == null ? "" : v;
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }
}
