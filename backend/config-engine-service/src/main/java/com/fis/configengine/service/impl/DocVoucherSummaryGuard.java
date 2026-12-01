package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Điều kiện Kết thúc nhập hàng của <b>Bảng kê phiếu nhập kho</b> (bang-ke-phieu-nhap-kho.md, qd-nhap-hang.md §Kết thúc — BA
 * bổ sung 30/10/2026, vòng 11), bật bằng dòng AP_DOMAIN {@code IMPORT_BRANCH_RULE / FINISH_REQUIRE_APPROVED_DOC_TYPE} (VALUE =
 * mã loại bảng kê, vd {@code BKPN}):
 * <ol>
 *   <li>mọi cặp <b>(Số hợp đồng × Điểm kho)</b> của nhánh có ít nhất 1 Phiếu nhập kho Đã duyệt đều phải có Bảng kê Đã duyệt;</li>
 *   <li>không còn Phiếu nhập kho Đã duyệt nào nằm ngoài các bảng kê Đã duyệt của cặp đó (phiếu duyệt sau khi bảng kê đã duyệt thì
 *       Hủy văn bản bảng kê rồi lập lại).</li>
 * </ol>
 * Không có Phiếu nhập kho Đã duyệt (vd nhánh kiểm kê không chênh lệch) ⇒ không đòi gì. Phiếu không có Số hợp đồng hoặc kho không
 * quy được lên cấp điểm kho không thuộc cặp nào (không lập được bảng kê cho nó) nên bỏ qua — nếu không nhánh sẽ không bao giờ Kết
 * thúc được.
 *
 * <p>Mỗi Phiếu nhập kho thuộc điểm kho của kho nó nhập vào (nhà kho / ngăn / lô → leo cây kho tới cấp SITE); phiếu nhập nhiều kho
 * thuộc nhiều cặp. Bảng kê ghi số phiếu ở cột {@code IMPORT_VOUCHER_NO} của lưới {@code VOUCHERS}. Chỉ đọc; chạy ngoài phạm vi quyền
 * dữ liệu như các luật Kết thúc khác (toàn vẹn dữ liệu, không phải dữ liệu hiển thị).</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocVoucherSummaryGuard {

    /** Khoá đầu form mang Số hợp đồng / kho — cùng khoá với nguồn SQL của lưới BKPN. */
    static final String CONTRACT_KEY = "CONTRACT_NO";
    static final String WAREHOUSE_KEY = "WAREHOUSE_ID";
    /** Lưới hàng của Phiếu nhập kho (kho riêng theo dòng nếu có, không thì kho đầu form). */
    static final String RECEIPT_GOODS_GRID = "GOODS";
    /** Lưới phiếu của Bảng kê và cột số phiếu trong đó (= số Phiếu nhập kho). */
    static final String SUMMARY_GRID = "VOUCHERS";
    static final String SUMMARY_VOUCHER_KEY = "IMPORT_VOUCHER_NO";
    private static final String WH_LEVEL_SITE = "SITE";
    /** Cây kho tối đa Cục → Chi cục → Điểm kho → Nhà kho → Ngăn → Lô; chặn PARENT_ID vòng. */
    private static final int MAX_DEPTH = 10;
    /** Id kho là số dương, tối đa 18 chữ số (vừa {@code Long}). */
    private static final int MAX_ID_DIGITS = 18;
    private static final String MSG_MISSING = "businessMinutes.execution.finish.voucherSummaryMissing";
    private static final String MSG_STALE = "businessMinutes.execution.finish.voucherSummaryStale";

    private final DocExecutionConfig exec;
    private final DocBranchKinds branchKinds;
    private final DocWorkflowSupport workflow;
    private final WarehouseRepository warehouseRepository;
    private final MessageHelper messageHelper;

    /** Một cặp (Số hợp đồng × Điểm kho). */
    private record Pair(String contractNo, Long siteId) {
    }

    /**
     * Kiểm điều kiện Kết thúc trên các chứng từ của nhánh ({@link DocExecutionStatusService#branchDocuments}).
     *
     * @throws ValidationException còn cặp chưa có bảng kê Đã duyệt, hoặc còn Phiếu nhập kho nằm ngoài bảng kê Đã duyệt
     */
    public void require(List<DocHeader> docs) {
        Set<String> summaryTypes = branchKinds.ruleValues(DocBranchKinds.Rule.FINISH_REQUIRE_APPROVED_DOC_TYPE);
        if (summaryTypes.isEmpty() || docs == null || docs.isEmpty()) {
            return;
        }
        Set<String> receiptTypes = upperSet(exec.list("receipt-doc-types"));
        DataScopeContext.runUnscoped(() -> check(docs, summaryTypes, receiptTypes));
    }

    private void check(List<DocHeader> docs, Set<String> summaryTypes, Set<String> receiptTypes) {
        Map<Long, Long> siteMemo = new HashMap<>();
        Map<Pair, Set<String>> receiptsByPair = receiptsByPair(docs, receiptTypes, siteMemo);
        if (receiptsByPair.isEmpty()) {
            return;
        }
        Map<Pair, Set<String>> coveredByPair = coveredByPair(docs, summaryTypes, siteMemo);
        List<String> missing = receiptsByPair.keySet().stream()
                .filter(pair -> !coveredByPair.containsKey(pair))
                .map(this::label)
                .toList();
        if (!missing.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(MSG_MISSING, String.join("; ", missing)));
        }
        List<String> outside = new ArrayList<>();
        receiptsByPair.forEach((pair, voucherNos) -> voucherNos.stream()
                .filter(no -> !coveredByPair.get(pair).contains(no))
                .filter(no -> !outside.contains(no))
                .forEach(outside::add));
        if (!outside.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage(MSG_STALE, String.join(", ", outside)));
        }
    }

    /** Số các Phiếu nhập kho Đã duyệt theo từng cặp (HĐ × điểm kho). */
    private Map<Pair, Set<String>> receiptsByPair(List<DocHeader> docs, Set<String> receiptTypes, Map<Long, Long> siteMemo) {
        Map<Pair, Set<String>> result = new LinkedHashMap<>();
        for (DocHeader d : docs) {
            if (!isApproved(d) || !receiptTypes.contains(upper(d.getDocTypeCode()))) {
                continue;
            }
            Map<String, String> attrs = workflow.getAttrs(d);
            String contractNo = text(attrs.get(CONTRACT_KEY));
            Set<Long> sites = sitesOfReceipt(d, attrs, siteMemo);
            if (contractNo == null || sites.isEmpty()) {
                log.debug("Phiếu {} Đã duyệt không có Số hợp đồng / điểm kho — không thuộc cặp nào, bỏ qua", voucherNo(d));
                continue;
            }
            for (Long site : sites) {
                result.computeIfAbsent(new Pair(contractNo, site), k -> new LinkedHashSet<>()).add(voucherNo(d));
            }
        }
        return result;
    }

    /** Số phiếu có trong các Bảng kê Đã duyệt theo từng cặp. */
    private Map<Pair, Set<String>> coveredByPair(List<DocHeader> docs, Set<String> summaryTypes, Map<Long, Long> siteMemo) {
        Map<Pair, Set<String>> result = new HashMap<>();
        for (DocHeader d : docs) {
            if (!isApproved(d) || !summaryTypes.contains(upper(d.getDocTypeCode()))) {
                continue;
            }
            Map<String, String> attrs = workflow.getAttrs(d);
            String contractNo = text(attrs.get(CONTRACT_KEY));
            Long site = siteOf(parseId(attrs.get(WAREHOUSE_KEY)), siteMemo);
            if (contractNo == null || site == null) {
                continue;
            }
            Set<String> numbers = result.computeIfAbsent(new Pair(contractNo, site), k -> new HashSet<>());
            for (Map<String, String> row : rowsOf(workflow.getGridAttrs(d.getDocHeaderId()), SUMMARY_GRID)) {
                String no = text(valueOf(row, SUMMARY_VOUCHER_KEY));
                if (no != null) {
                    numbers.add(no);
                }
            }
        }
        return result;
    }

    /** Điểm kho của phiếu: kho trên từng dòng hàng, dòng không có thì kho đầu form (như nguồn SQL của lưới Bảng kê). */
    private Set<Long> sitesOfReceipt(DocHeader doc, Map<String, String> attrs, Map<Long, Long> siteMemo) {
        Long headerWarehouse = parseId(attrs.get(WAREHOUSE_KEY));
        List<Map<String, String>> rows = rowsOf(workflow.getGridAttrs(doc.getDocHeaderId()), RECEIPT_GOODS_GRID);
        Set<Long> sites = new LinkedHashSet<>();
        if (rows.isEmpty()) {
            addSite(sites, headerWarehouse, siteMemo);
            return sites;
        }
        for (Map<String, String> row : rows) {
            Long rowWarehouse = parseId(valueOf(row, WAREHOUSE_KEY));
            addSite(sites, rowWarehouse != null ? rowWarehouse : headerWarehouse, siteMemo);
        }
        return sites;
    }

    private void addSite(Set<Long> sites, Long warehouseId, Map<Long, Long> siteMemo) {
        Long site = siteOf(warehouseId, siteMemo);
        if (site != null) {
            sites.add(site);
        }
    }

    /** Kho cha cấp SITE (kể cả chính nó); không có thì null. Nhớ kết quả theo kho trong một lần kiểm. */
    private Long siteOf(Long warehouseId, Map<Long, Long> siteMemo) {
        if (warehouseId == null) {
            return null;
        }
        if (siteMemo.containsKey(warehouseId)) {
            return siteMemo.get(warehouseId);
        }
        Long found = null;
        Long current = warehouseId;
        for (int i = 0; current != null && i < MAX_DEPTH; i++) {
            Warehouse w = warehouseRepository.findById(current).orElse(null);
            if (w == null) {
                break;
            }
            if (WH_LEVEL_SITE.equalsIgnoreCase(w.getWhLevel())) {
                found = w.getId();
                break;
            }
            current = w.getParentId();
        }
        siteMemo.put(warehouseId, found);
        return found;
    }

    /** "HĐ <số> – <tên điểm kho>" — đúng dạng câu báo của prototype. */
    private String label(Pair pair) {
        String name = warehouseRepository.findById(pair.siteId()).map(Warehouse::getName).orElse(String.valueOf(pair.siteId()));
        return "HĐ " + pair.contractNo() + " – " + name;
    }

    private static boolean isApproved(DocHeader d) {
        return AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus());
    }

    /** Số phiếu để so với cột {@code IMPORT_VOUCHER_NO} của bảng kê (= DOC_NO của phiếu). */
    private static String voucherNo(DocHeader d) {
        String no = text(d.getDocNo());
        return no != null ? no : "#" + d.getDocHeaderId();
    }

    /** Dòng của lưới (khoá lưới không phân biệt hoa thường); lưới không có thì rỗng. */
    private static List<Map<String, String>> rowsOf(Map<String, List<Map<String, String>>> grids, String gridKey) {
        if (grids == null) {
            return List.of();
        }
        for (Map.Entry<String, List<Map<String, String>>> e : grids.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(gridKey)) {
                return e.getValue() == null ? List.of() : e.getValue();
            }
        }
        return List.of();
    }

    private static String valueOf(Map<String, String> row, String key) {
        if (row == null) {
            return null;
        }
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                return e.getValue();
            }
        }
        return null;
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Long parseId(String raw) {
        String s = text(raw);
        if (s == null || s.length() > MAX_ID_DIGITS || !s.chars().allMatch(Character::isDigit)) {
            return null;
        }
        return Long.valueOf(s);
    }

    private static String upper(String s) {
        return s == null ? "" : s.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> upperSet(List<String> values) {
        Set<String> result = new HashSet<>();
        values.forEach(v -> result.add(upper(v)));
        return result;
    }
}
