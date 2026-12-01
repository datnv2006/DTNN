package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocGridAttrService;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Trạng thái node "Nhập hàng vào kho" (Vật tư, NHVK): chứng từ không có vòng đời văn bản — trạng thái suy từ số serial
 * đã nhập so với Số lượng thực nhập của Phiếu nhập kho (nhap-hang-vao-kho.md §Trạng thái, 0-thiet-ke-tong-quan.md §4.3).
 * <ul>
 *   <li>{@value #COMPLETED}: tổng số lượng (lưới lô: cột số lượng; lưới thiết bị: mỗi dòng 1) = Số lượng thực nhập.</li>
 *   <li>{@value #IN_PROGRESS}: chưa đủ.</li>
 *   <li>{@value #VOUCHER_CANCELLED}: Phiếu nhập kho của bản ghi đã hủy.</li>
 * </ul>
 *
 * <p>Chỉ đếm lưới của kiểu serial đang chọn ({@code type-grids}, vd {@code 1:SERIAL_LOT,2:SERIAL,3:SERIAL}) — đổi kiểu
 * thì dòng cũ của lưới kiểu khác (vẫn còn trong DOC_GRID_ATTR) không bị cộng. Chưa chọn kiểu thì dùng {@code grids}.
 * Lưới bộ phận ({@code part-grids}) không tính vào số lượng, chỉ dùng cho kiểm trùng serial.</p>
 *
 * <p>Trạng thái + số đã nhập cũng được GHI vào DOC_ATTR ({@code progress-field}, {@code entered-field}) lúc lưu và lúc
 * phiếu nhập bị hủy — để cột / lọc *Trạng thái* của danh sách dùng cơ chế cột DOC_ATTR sẵn có.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocSerialProgress {

    public static final String IN_PROGRESS = "DangNhap";
    public static final String COMPLETED = "HoanThanh";
    public static final String VOUCHER_CANCELLED = "HuyTheoPhieu";

    private final DocWorkflowSupport workflow;
    private final DocExecutionConfig exec;
    private final DocHeaderRepository docHeaderRepository;
    private final MessageHelper messageHelper;

    /** Ghi trạng thái khi phiếu nhập bị hủy; null khi dựng tay trong test (bỏ ghi). */
    private DocAttrService docAttrService;

    @Autowired(required = false)
    void setDocAttrService(DocAttrService docAttrService) {
        this.docAttrService = docAttrService;
    }

    /** Xoá serial khi phiếu nhập đổi Số lượng thực nhập; null khi dựng tay trong test (bỏ ghi). */
    private DocGridAttrService gridAttrService;

    @Autowired(required = false)
    void setGridAttrService(DocGridAttrService gridAttrService) {
        this.gridAttrService = gridAttrService;
    }

    /** Khoá ô Số lượng thực nhập trên lưới của phiếu nhập (cộng mọi dòng) — cùng nguồn ô {@code expected-field}. */
    private String voucherQtyField() {
        return exec.text("serial-progress.voucher-qty-field");
    }

    /** Loại chứng từ có trạng thái suy theo serial (cách nhau dấu phẩy). */
    private String docTypes() {
        return exec.text("serial-progress.doc-types");
    }

    /** Khoá Số lượng thực nhập (theo phiếu NK) trên chứng từ. */
    private String expectedField() {
        return exec.text("serial-progress.expected-field");
    }

    /** Lưới serial được đếm khi chứng từ chưa chọn kiểu serial (dữ liệu cũ). */
    private String gridKeys() {
        return exec.text("serial-progress.grids");
    }

    /** Cột số lượng của dòng (kiểu lô); dòng không có cột này tính là 1 (kiểu thiết bị). */
    private String qtyColumns() {
        return exec.text("serial-progress.qty-columns");
    }

    /** Lưới đếm theo kiểu: {@code <kiểu>:<lưới>} cách nhau dấu phẩy. */
    private String typeGrids() {
        return exec.text("serial-progress.type-grids");
    }

    /** Lưới serial bộ phận theo kiểu (không tính số lượng): {@code <kiểu>:<lưới>}. */
    private String partGrids() {
        return exec.text("serial-progress.part-grids");
    }

    public boolean appliesTo(String docTypeCode) {
        return docTypeCode != null && codes(docTypes()).contains(docTypeCode.trim().toUpperCase(Locale.ROOT));
    }

    public String typeField() {
        return exec.text("serial-progress.type-field");
    }

    /** Khoá DOC_ATTR mà {@link #annotate} đọc (SL dự kiến, kiểu serial) — người gọi chỉ cần nạp các khoá này. */
    public Set<String> attrKeys() {
        Set<String> keys = new java.util.HashSet<>();
        for (String k : new String[]{expectedField(), typeField()}) {
            if (k != null && !k.isBlank()) {
                keys.add(k.trim());
            }
        }
        return keys;
    }

    public String progressField() {
        return exec.text("serial-progress.progress-field");
    }

    public String enteredField() {
        return exec.text("serial-progress.entered-field");
    }

    /** Điền trạng thái suy ra cho node thuộc loại cấu hình; {@code attrs} = DOC_ATTR đã đọc theo lô của các node. */
    public void annotate(List<DocDecisionTreeDto.Doc> docs, Map<Long, Map<String, String>> attrs) {
        for (DocDecisionTreeDto.Doc d : docs) {
            if (d.getDocHeaderId() == null || !appliesTo(d.getDocTypeCode())) {
                continue;
            }
            Map<String, String> own = attrs == null ? Map.of() : attrs.getOrDefault(d.getDocHeaderId(), Map.of());
            BigDecimal expected = toDecimal(own.get(expectedField()));
            BigDecimal entered = enteredQty(workflow.getGridAttrs(d.getDocHeaderId()), own.get(typeField()));
            String status = status(d.getVoucherNo(), entered, expected);
            d.setProgressQty(entered);
            d.setExpectedQty(expected);
            d.setProgressStatus(status);
            d.setProgressStatusName(messageHelper.getMessage("serialProgress." + status));
        }
    }

    /** Chứng từ theo serial còn hiệu lực trỏ về phiếu nhập {@code voucher} qua VOUCHER_NO. */
    public List<DocHeader> docsOfVoucher(DocHeader voucher) {
        if (voucher == null || voucher.getDocNo() == null || voucher.getDocNo().isBlank()
                || !AppConstants.Direction.IMPORT.equals(voucher.getDirection()) || appliesTo(voucher.getDocTypeCode())) {
            return List.of();
        }
        return DataScopeContext.runUnscoped(() -> docHeaderRepository.findByDocTypeCodeInAndVoucherNoAndStatus(
                codes(docTypes()), voucher.getDocNo().trim(), AppConstants.Status.ACTIVE_CODE));
    }

    /**
     * Phiếu nhập bị xoá (Dự thảo) ⇒ chứng từ serial của nó xoá theo (xoá mềm) — nhap-hang-vao-kho.md: "phiếu bị xóa … thì
     * serial của phiếu xóa theo" (BA chốt vòng 8 Q18).
     */
    public void onVoucherDeleted(DocHeader voucher, String user) {
        for (DocHeader d : docsOfVoucher(voucher)) {
            d.setStatus(AppConstants.Status.INACTIVE_CODE);
            d.setUpdatedBy(user);
            d.setUpdatedAt(java.time.LocalDateTime.now(java.time.ZoneId.systemDefault()));
            docHeaderRepository.save(d);
            log.info("Phiếu nhập {} xoá ⇒ xoá chứng từ serial id={}", voucher.getDocNo(), d.getDocHeaderId());
        }
    }

    /**
     * Phiếu nhập vừa lưu: Số lượng thực nhập (tổng ô {@code voucher-qty-field} trên lưới phiếu) khác số đã ghi ở chứng từ
     * serial ⇒ xoá serial đã nhập, ghi lại số lượng mới, trạng thái Đang nhập (BA chốt vòng 8 Q18).
     */
    public void onVoucherSaved(DocHeader voucher, Map<String, List<Map<String, String>>> voucherGrids) {
        if (docAttrService == null || gridAttrService == null) {
            return;
        }
        List<DocHeader> docs = docsOfVoucher(voucher);
        if (docs.isEmpty()) {
            return;
        }
        BigDecimal total = voucherQty(voucherGrids);
        for (DocHeader d : docs) {
            BigDecimal old = toDecimal(workflow.getAttrs(d).get(expectedField()));
            if (old == null ? total == null : total != null && old.compareTo(total) == 0) {
                continue;
            }
            Map<String, List<Map<String, String>>> cleared = new LinkedHashMap<>();
            allSerialGrids().forEach(g -> cleared.put(g, List.of()));
            gridAttrService.replaceGridAttrs(d.getDocHeaderId(), cleared);
            Map<String, String> attrs = new HashMap<>();
            attrs.put(expectedField(), total == null ? "" : total.stripTrailingZeros().toPlainString());
            attrs.put(enteredField(), "0");
            attrs.put(progressField(), IN_PROGRESS);
            docAttrService.upsertAttrs(d.getDocHeaderId(), attrs);
            log.info("Phiếu nhập {} đổi Số lượng thực nhập {} → {} ⇒ xoá serial của chứng từ id={}", voucher.getDocNo(),
                    old, total, d.getDocHeaderId());
        }
    }

    /** Tổng ô Số lượng thực nhập trên mọi lưới của phiếu; không có dòng nào thì null. */
    private BigDecimal voucherQty(Map<String, List<Map<String, String>>> grids) {
        BigDecimal total = null;
        if (grids == null) {
            return null;
        }
        for (List<Map<String, String>> rows : grids.values()) {
            for (Map<String, String> row : rows == null ? List.<Map<String, String>>of() : rows) {
                total = plus(total, rowQty(row));
            }
        }
        return total;
    }

    /** Tổng các ô Số lượng thực nhập của một dòng lưới; không có ô nào thì null. */
    private BigDecimal rowQty(Map<String, String> row) {
        BigDecimal sum = null;
        for (Map.Entry<String, String> cell : row.entrySet()) {
            BigDecimal qty = voucherQtyField().equalsIgnoreCase(cell.getKey()) ? toDecimal(cell.getValue()) : null;
            sum = plus(sum, qty);
        }
        return sum;
    }

    private static BigDecimal plus(BigDecimal total, BigDecimal qty) {
        if (qty == null) {
            return total;
        }
        return total == null ? qty : total.add(qty);
    }

    /** Số lượng thực nhập đã ghi trên chứng từ serial ({@code expected-field}). */
    public BigDecimal expectedQty(Map<String, String> attrs) {
        return attrs == null ? null : toDecimal(attrs.get(expectedField()));
    }

    /**
     * Chứng từ serial của phiếu {@code voucher} còn {@value #IN_PROGRESS}: {@code "<số chứng từ> (<đã nhập>/<thực nhập>)"}
     * theo thứ tự id; rỗng = phiếu không có chứng từ serial hoặc đã đủ.
     */
    public List<String> inProgressOfVoucher(DocHeader voucher) {
        List<String> found = new ArrayList<>();
        for (DocHeader d : docsOfVoucher(voucher)) {
            Map<String, String> own = workflow.getAttrs(d);
            own = own == null ? Map.of() : own;
            BigDecimal entered = enteredQty(workflow.getGridAttrs(d.getDocHeaderId()), own.get(typeField()));
            BigDecimal expected = toDecimal(own.get(expectedField()));
            if (IN_PROGRESS.equals(status(d.getVoucherNo(), entered, expected))) {
                String no = d.getDocNo() == null || d.getDocNo().isBlank() ? "#" + d.getDocHeaderId() : d.getDocNo().trim();
                found.add(no + " (" + entered.stripTrailingZeros().toPlainString() + "/"
                        + (expected == null ? "?" : expected.stripTrailingZeros().toPlainString()) + ")");
            }
        }
        return found;
    }

    /** Trạng thái tính lại từ dữ liệu đã lưu của chứng từ {@code doc} (Kết thúc nhập hàng kiểm còn Đang nhập). */
    public String statusOf(DocHeader doc) {
        Map<String, String> own = workflow.getAttrs(doc);
        own = own == null ? Map.of() : own;
        BigDecimal entered = enteredQty(workflow.getGridAttrs(doc.getDocHeaderId()), own.get(typeField()));
        return status(doc.getVoucherNo(), entered, toDecimal(own.get(expectedField())));
    }

    /**
     * {@code attrs} kèm số đã nhập serial + mã trạng thái tính từ lưới của kiểu đang chọn — gọi lúc lưu, sau các bước tự
     * điền (DEFAULT_EXPR) để BE thắng giá trị client. Loại chứng từ không áp dụng thì trả nguyên.
     */
    public Map<String, String> withProgressAttrs(String docTypeCode, String voucherNo, Map<String, String> attrs,
                                                 Map<String, List<Map<String, String>>> grids) {
        if (!appliesTo(docTypeCode) || attrs == null) {
            return attrs;
        }
        BigDecimal entered = enteredQty(grids, attrs.get(typeField()));
        Map<String, String> out = new LinkedHashMap<>(attrs);
        out.put(enteredField(), entered.stripTrailingZeros().toPlainString());
        out.put(progressField(), status(voucherNo, entered, toDecimal(attrs.get(expectedField()))));
        return out;
    }

    /**
     * Phiếu nhập {@code voucher} vừa hủy: chứng từ theo serial trỏ về nó chuyển {@value #VOUCHER_CANCELLED}
     * (nhap-hang-vao-kho.md §Khi Phiếu nhập kho bị hủy).
     */
    public void markVoucherCancelled(DocHeader voucher) {
        if (voucher == null || docAttrService == null || voucher.getDocNo() == null
                || !AppConstants.Direction.IMPORT.equals(voucher.getDirection())) {
            return;
        }
        List<DocHeader> docs = DataScopeContext.runUnscoped(() -> docHeaderRepository
                .findByDocTypeCodeInAndVoucherNoAndStatus(codes(docTypes()), voucher.getDocNo().trim(),
                        AppConstants.Status.ACTIVE_CODE));
        for (DocHeader d : docs) {
            docAttrService.upsertAttrs(d.getDocHeaderId(), new HashMap<>(Map.of(progressField(), VOUCHER_CANCELLED)));
            log.info("Phiếu nhập {} hủy ⇒ chứng từ serial id={} chuyển {}", voucher.getDocNo(), d.getDocHeaderId(),
                    VOUCHER_CANCELLED);
        }
    }

    /**
     * Phiếu nhập {@code voucher} vừa đổi trạng thái duyệt (Từ chối, hoặc gửi duyệt lại / duyệt bản đã Từ chối): ghi lại trạng
     * thái lưu ở DOC_ATTR của chứng từ serial (cột / lọc của danh sách) theo trạng thái MỚI của phiếu — Từ chối ⇒
     * {@value #VOUCHER_CANCELLED} (nhap-hang-vao-kho.md: "Hủy theo phiếu = PNK Từ chối hoặc Đã hủy", serial được giải phóng);
     * phiếu được gửi lại ⇒ tính lại theo số đã nhập. Trạng thái trên cây / Kết thúc vẫn suy lúc đọc ({@link #status}).
     */
    public void onVoucherStatusChanged(DocHeader voucher) {
        if (voucher == null || docAttrService == null) {
            return;
        }
        boolean released = releasesSerials(voucher.getApprovalStatus());
        for (DocHeader d : docsOfVoucher(voucher)) {
            Map<String, String> own = workflow.getAttrs(d);
            own = own == null ? Map.of() : own;
            String next = released ? VOUCHER_CANCELLED : progressOf(
                    enteredQty(workflow.getGridAttrs(d.getDocHeaderId()), own.get(typeField())),
                    toDecimal(own.get(expectedField())));
            if (!next.equals(own.get(progressField()))) {
                docAttrService.upsertAttrs(d.getDocHeaderId(), new HashMap<>(Map.of(progressField(), next)));
                log.info("Phiếu nhập {} {} ⇒ chứng từ serial id={} chuyển {}", voucher.getDocNo(),
                        voucher.getApprovalStatus(), d.getDocHeaderId(), next);
            }
        }
    }

    /** Hủy theo phiếu &gt; đủ số lượng &gt; đang nhập. Chưa biết Số lượng thực nhập thì chưa coi là đủ. */
    String status(String voucherNo, BigDecimal entered, BigDecimal expected) {
        if (voucherCancelled(voucherNo)) {
            return VOUCHER_CANCELLED;
        }
        return progressOf(entered, expected);
    }

    private static String progressOf(BigDecimal entered, BigDecimal expected) {
        return expected != null && expected.signum() > 0 && entered.compareTo(expected) >= 0 ? COMPLETED : IN_PROGRESS;
    }

    /** Phiếu nhập Từ chối / Đã hủy giải phóng serial (vòng 9 Q9) — cùng luật kiểm trùng serial của {@code DocImportSerialRules}. */
    public static boolean releasesSerials(String voucherApprovalStatus) {
        return AppConstants.ApprovalStatus.CANCELLED.equals(voucherApprovalStatus)
                || AppConstants.ApprovalStatus.REJECTED.equals(voucherApprovalStatus);
    }

    /** Tổng số lượng đã nhập serial trên các lưới đếm khi chưa biết kiểu (dữ liệu cũ). */
    BigDecimal enteredQty(Map<String, List<Map<String, String>>> grids) {
        return enteredQty(grids, null);
    }

    /** Tổng số lượng đã nhập serial trên lưới của kiểu {@code serialType}; kiểu trống/lạ ⇒ lưới {@code grids}. */
    BigDecimal enteredQty(Map<String, List<Map<String, String>>> grids, String serialType) {
        Set<String> wanted = countedGrids(serialType);
        Set<String> qtyCols = codes(qtyColumns());
        BigDecimal total = BigDecimal.ZERO;
        if (grids == null) {
            return total;
        }
        for (Map.Entry<String, List<Map<String, String>>> grid : grids.entrySet()) {
            if (grid.getKey() == null || grid.getValue() == null
                    || !wanted.contains(grid.getKey().trim().toUpperCase(Locale.ROOT))) {
                continue;
            }
            for (Map<String, String> row : grid.getValue()) {
                if (hasSerial(row)) {
                    total = total.add(rowQty(row, qtyCols));
                }
            }
        }
        return total;
    }

    /** Lưới tính số lượng của kiểu {@code serialType}. */
    public Set<String> countedGrids(String serialType) {
        Set<String> byType = byType(typeGrids(), serialType);
        return byType.isEmpty() ? codes(gridKeys()) : byType;
    }

    /** Mọi lưới mang serial cần kiểm trùng của kiểu {@code serialType}: lưới đếm + lưới bộ phận. */
    public List<String> serialGrids(String serialType) {
        List<String> out = new ArrayList<>(countedGrids(serialType));
        byType(partGrids(), serialType).stream().filter(g -> !out.contains(g)).forEach(out::add);
        return out;
    }

    /** Mọi lưới serial có thể có của mọi kiểu (để tra trùng ở chứng từ khác). */
    public Set<String> allSerialGrids() {
        Set<String> all = new java.util.LinkedHashSet<>(codes(gridKeys()));
        for (String csv : List.of(typeGrids(), partGrids())) {
            pairs(csv).values().forEach(all::addAll);
        }
        return all;
    }

    public Set<String> docTypeCodes() {
        return codes(docTypes());
    }

    /** Dòng có serial (dòng trống do FE thêm dư không tính). Dòng không có cột SERIAL_NO (lưới cũ) vẫn tính. */
    private static boolean hasSerial(Map<String, String> row) {
        for (Map.Entry<String, String> cell : row.entrySet()) {
            if ("SERIAL_NO".equalsIgnoreCase(cell.getKey())) {
                return cell.getValue() != null && !cell.getValue().isBlank();
            }
        }
        return true;
    }

    private static BigDecimal rowQty(Map<String, String> row, Set<String> qtyCols) {
        for (Map.Entry<String, String> cell : row.entrySet()) {
            if (cell.getKey() != null && qtyCols.contains(cell.getKey().toUpperCase(Locale.ROOT))) {
                BigDecimal qty = toDecimal(cell.getValue());
                return qty == null ? BigDecimal.ZERO : qty;
            }
        }
        return BigDecimal.ONE;
    }

    private boolean voucherCancelled(String voucherNo) {
        if (voucherNo == null || voucherNo.isBlank()) {
            return false;
        }
        List<DocHeader> found = DataScopeContext.runUnscoped(() -> docHeaderRepository
                .findByDirectionAndDocNoOrderByDocHeaderIdDesc(AppConstants.Direction.IMPORT, voucherNo.trim()));
        return found.stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()))
                .findFirst()
                .map(h -> releasesSerials(h.getApprovalStatus()))
                .orElse(false);
    }

    private static Set<String> byType(String csv, String serialType) {
        if (serialType == null || serialType.isBlank()) {
            return Set.of();
        }
        return pairs(csv).getOrDefault(serialType.trim(), Set.of());
    }

    /** {@code 1:A,2:B,3:B} ⇒ {@code {1=[A], 2=[B], 3=[B]}} (lưới viết hoa). */
    private static Map<String, Set<String>> pairs(String csv) {
        Map<String, Set<String>> out = new LinkedHashMap<>();
        if (csv == null) {
            return out;
        }
        for (String item : csv.split(",")) {
            String[] kv = item.split(":", 2);
            if (kv.length == 2 && !kv[0].isBlank() && !kv[1].isBlank()) {
                out.computeIfAbsent(kv[0].trim(), k -> new java.util.LinkedHashSet<>())
                        .add(kv[1].trim().toUpperCase(Locale.ROOT));
            }
        }
        return out;
    }

    private static Set<String> codes(String csv) {
        return csv == null ? Set.of() : Arrays.stream(csv.split(","))
                .map(s -> s.trim().toUpperCase(Locale.ROOT))
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private static BigDecimal toDecimal(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
