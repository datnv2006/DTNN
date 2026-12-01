package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFinishCheckDto;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Goods;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.repository.GoodsRepository;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Kết thúc xuất hàng của nhánh QĐ cấp Chi cục (quyet-dinh-xuat-giao-nhiem-vu.md §6.3 "Đối chiếu số lượng khi kết thúc";
 * checklist xuất hàng 2.2): so số lượng giao trên lưới hàng của chính QĐ với SL thực xuất trên các Phiếu xuất kho
 * <b>Đã duyệt</b> của nhánh, theo từng mặt hàng + ĐVT (không cộng gộp khác ĐVT — §5.3). Phiếu hao hụt không tính. Lệch thì
 * bắt buộc Lý do chênh lệch, ghi vào QĐ; nhập lý do rồi vẫn cho kết thúc (nghiệp vụ chấp nhận chênh lệch, chỉ cần giải
 * trình). Chiều nhập không đi qua lớp này ({@link DocImportQuotaService}). Mọi truy vấn bỏ phạm vi quyền: toàn vẹn dữ liệu.
 *
 * <p>Hàng quản lý theo serial (Vật tư — {@link StockPostingRepository#serialTracked}, hoặc phiếu đã có chứng từ serial):
 * số đã xuất = số serial trên các chứng từ loại {@code DOC_EXECUTION_CONFIG.export-serial-doc-types} <b>Đã duyệt</b> trỏ về
 * phiếu (VOUCHER_NO), không lấy SL thực xuất (quyet-dinh-xuat-giao-nhiem-vu.md §6.3; xuat-hang-theo-serial.md BR9). Khoá
 * rỗng = luôn lấy SL thực xuất.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocExportFinishService {

    /** Lý do chênh lệch khi Kết thúc xuất hàng — DOC_ATTR của QĐ đầu nhánh. */
    public static final String DIFF_REASON_ATTR = "EXPORT_QTY_DIFF_REASON";

    private static final int MAX_NODES = 200;
    private static final int REASON_MAX_LENGTH = 1000;
    private static final String GOODS_COL = "GOODS_ID";
    private static final String UOM_COL = "UOM";
    private static final String ASSIGNED_QTY_COL = "DOC_QTY";
    private static final String ISSUED_QTY_COL = "ACTUAL_QTY";
    private static final String WAREHOUSE_COL = "WAREHOUSE_ID";

    private final DocAttrRepository docAttrRepository;
    private final DocExecutionConfig exec;
    private final DocAttrService docAttrService;
    private final GoodsRepository goodsRepository;
    private final DocWorkflowSupport workflow;
    private final DocExecutionStatusService executionStatus;
    private final MessageHelper messageHelper;
    private final DocReplacementResolver replacement;
    private final DocHeaderRepository docHeaderRepository;
    private final StockPostingRepository stockRepository;

    /** Lưới hàng của QĐ xuất mang số lượng giao, cách nhau dấu phẩy. */
    private String goodsGridKeys() {
        return exec.text("export-goods-grid-keys");
    }

    /** Loại chứng từ tính vào "Đã xuất" (Phiếu xuất kho), cách nhau dấu phẩy. */
    private String issueDocTypes() {
        return exec.text("export-issue-doc-types");
    }

    /** Loại chứng từ serial (Xuất hàng theo serial) — số serial Đã duyệt là số đã xuất của hàng theo serial. */
    private String serialDocTypes() {
        return exec.text("export-serial-doc-types");
    }

    /** Kết quả đối chiếu cho popup Kết thúc xuất hàng — không ghi gì. QĐ không phải chiều xuất ⇒ rỗng. */
    public DocFinishCheckDto check(DocHeader head) {
        return DataScopeContext.runUnscoped(() -> DocFinishCheckDto.builder()
                .shortfalls(differences(head))
                .reason(recordedReason(head))
                .build());
    }

    /**
     * Gọi trong giao dịch Kết thúc xuất hàng: lệch mà không có lý do thì chặn (cả giao dịch rollback); có thì ghi lý do vào
     * QĐ. Khớp ⇒ bỏ qua lý do client gửi. QĐ không phải chiều xuất ⇒ không làm gì.
     */
    public void requireReasonIfDifferent(DocHeader head, String reason) {
        if (!isExport(head)) {
            return;
        }
        List<DocFinishCheckDto.Line> lines = DataScopeContext.runUnscoped(() -> differences(head));
        if (lines.isEmpty()) {
            return;
        }
        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            String goods = lines.stream().map(DocFinishCheckDto.Line::getGoodsName).collect(Collectors.joining(", "));
            throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.finish.exportDiffReasonRequired", goods));
        }
        if (trimmed.length() > REASON_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.execution.finish.shortfallReasonTooLong", String.valueOf(REASON_MAX_LENGTH)));
        }
        docAttrService.upsertAttrs(head.getDocHeaderId(), Map.of(DIFF_REASON_ATTR, trimmed));
        log.info("Kết thúc xuất hàng lệch số lượng: docHeaderId={}, số dòng lệch={}", head.getDocHeaderId(), lines.size());
    }

    /**
     * Dòng lệch theo (mặt hàng, ĐVT): {@code quota} = SL giao, {@code imported} = đã xuất, {@code missing} = giao − đã xuất
     * (dương: xuất thiếu, âm: xuất thừa). Mặt hàng có trên phiếu mà QĐ không giao cũng là dòng lệch (giao 0).
     */
    List<DocFinishCheckDto.Line> differences(DocHeader head) {
        if (!isExport(head)) {
            return List.of();
        }
        Map<Key, BigDecimal> assigned = new LinkedHashMap<>();
        Map<Key, String> uomLabels = new HashMap<>();
        sumGrid(workflow.getGridAttrs(head.getDocHeaderId()), codes(goodsGridKeys()), ASSIGNED_QTY_COL, assigned, uomLabels);
        if (assigned.isEmpty()) {
            return List.of(); // QĐ không khai hàng giao ⇒ không có gì để đối chiếu
        }
        Map<Key, BigDecimal> issued = issuedQty(head.getDocHeaderId(), uomLabels);
        Set<Key> keys = new LinkedHashSet<>(assigned.keySet());
        keys.addAll(issued.keySet());
        Map<Long, String> names = goodsRepository.findAllById(keys.stream().map(Key::goodsId).distinct().toList()).stream()
                .collect(Collectors.toMap(Goods::getGoodsId, Goods::getGoodsName, (a, b) -> a));
        List<DocFinishCheckDto.Line> lines = new ArrayList<>();
        for (Key key : keys) {
            BigDecimal target = assigned.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal done = issued.getOrDefault(key, BigDecimal.ZERO);
            BigDecimal diff = target.subtract(done);
            if (diff.signum() != 0) {
                lines.add(DocFinishCheckDto.Line.builder()
                        .goodsId(key.goodsId())
                        .goodsName(names.getOrDefault(key.goodsId(), String.valueOf(key.goodsId())))
                        .uom(key.uom().isEmpty() ? null : uomLabels.getOrDefault(key, key.uom()))
                        .quota(target)
                        .imported(done)
                        .missing(diff)
                        .build());
            }
        }
        return lines;
    }

    /** Tổng SL thực xuất theo (mặt hàng, ĐVT) của Phiếu xuất kho Đã duyệt dưới QĐ {@code headId} (thẳng hoặc qua QĐ con). */
    private Map<Key, BigDecimal> issuedQty(Long headId, Map<Key, String> uomLabels) {
        Map<Key, BigDecimal> issued = new HashMap<>();
        Set<String> issueTypes = codes(issueDocTypes());
        Set<String> serialTypes = codes(serialDocTypes());
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(headId));
        while (!queue.isEmpty() && visited.size() < MAX_NODES) {
            Long current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            for (DocHeader child : replacement.decisionChildren(current)) {
                if (executionStatus.appliesTo(child.getDocTypeCode())) {
                    queue.add(child.getDocHeaderId());
                } else if (isApprovedIssue(child, issueTypes)) {
                    addIssued(child, serialTypes, issued, uomLabels);
                }
            }
        }
        return issued;
    }

    /**
     * Cộng phần đã xuất của một phiếu: dòng hàng theo serial ⇒ số serial Đã duyệt của phiếu cho mặt hàng đó (một lần mỗi mặt
     * hàng, ĐVT của dòng đầu); dòng khác ⇒ SL thực xuất.
     */
    private void addIssued(DocHeader voucher, Set<String> serialTypes, Map<Key, BigDecimal> issued,
                           Map<Key, String> uomLabels) {
        Map<String, List<Map<String, String>>> grids = workflow.getGridAttrs(voucher.getDocHeaderId());
        List<DocHeader> serialDocs = serialTypes.isEmpty() || ValidationUtils.isBlank(voucher.getDocNo()) ? List.of()
                : docHeaderRepository.findByDocTypeCodeInAndVoucherNoAndStatus(serialTypes, voucher.getDocNo().trim(),
                AppConstants.Status.ACTIVE_CODE);
        if (serialTypes.isEmpty()) {
            sumGrid(grids, null, ISSUED_QTY_COL, issued, uomLabels);
            return;
        }
        Long headerWarehouse = toLong(attrValue(voucher.getDocHeaderId(), WAREHOUSE_COL));
        Map<String, List<Map<String, String>>> plain = new LinkedHashMap<>();
        Set<Long> counted = new HashSet<>();
        grids.forEach((gridKey, rows) -> {
            if (rows == null) {
                return;
            }
            for (Map<String, String> row : rows) {
                Long goodsId = toLong(row.get(GOODS_COL));
                Long warehouseId = toLong(row.get(WAREHOUSE_COL));
                boolean tracked = goodsId != null && (!serialDocs.isEmpty()
                        || stockRepository.serialTracked(warehouseOrDefault(warehouseId, headerWarehouse), goodsId));
                if (!tracked) {
                    plain.computeIfAbsent(gridKey, k -> new ArrayList<>()).add(row);
                } else if (counted.add(goodsId)) {
                    String uom = trimmedOrEmpty(row.get(UOM_COL));
                    Key key = new Key(goodsId, normalizeUom(uom));
                    issued.merge(key, BigDecimal.valueOf(approvedSerials(serialDocs, goodsId)), BigDecimal::add);
                    uomLabels.putIfAbsent(key, uom);
                }
            }
        });
        sumGrid(plain, null, ISSUED_QTY_COL, issued, uomLabels);
    }

    private static Long warehouseOrDefault(Long warehouseId, Long headerWarehouse) {
        return warehouseId != null ? warehouseId : headerWarehouse;
    }

    private static String trimmedOrEmpty(String value) {
        return value == null ? "" : value.trim();
    }

    /** Số serial trên các chứng từ serial Đã duyệt của mặt hàng {@code goodsId} (chứng từ không ghi mặt hàng thì tính). */
    private long approvedSerials(List<DocHeader> serialDocs, Long goodsId) {
        return serialDocs.stream()
                .filter(d -> AppConstants.ApprovalStatus.APPROVED.equals(d.getApprovalStatus()))
                .filter(d -> {
                    Long docGoods = toLong(attrValue(d.getDocHeaderId(), GOODS_COL));
                    return docGoods == null || docGoods.equals(goodsId);
                })
                .mapToLong(d -> stockRepository.serialGridValues(d.getDocHeaderId()).size())
                .sum();
    }

    private String attrValue(Long docHeaderId, String fieldKey) {
        DocAttr attr = docAttrRepository.findByDocHeaderIdAndFieldKey(docHeaderId, fieldKey);
        return attr == null ? null : attr.getValue();
    }

    private static boolean isApprovedIssue(DocHeader h, Set<String> issueTypes) {
        return h.getDocTypeCode() != null && issueTypes.contains(h.getDocTypeCode().trim().toUpperCase())
                && AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus());
    }

    /**
     * Cộng cột {@code qtyCol} theo (mặt hàng, ĐVT); {@code gridKeys} null ⇒ mọi lưới có cột mặt hàng. {@code uomLabels}: ĐVT
     * hiển thị của khoá — lần gặp đầu (lưới QĐ trước, rồi phiếu).
     */
    private static void sumGrid(Map<String, List<Map<String, String>>> grids, Set<String> gridKeys, String qtyCol,
                                Map<Key, BigDecimal> into, Map<Key, String> uomLabels) {
        grids.forEach((gridKey, rows) -> {
            if (rows == null || gridKey == null || (gridKeys != null && !gridKeys.contains(gridKey.toUpperCase()))) {
                return;
            }
            for (Map<String, String> row : rows) {
                Long goodsId = toLong(row.get(GOODS_COL));
                if (goodsId != null) {
                    String uom = row.get(UOM_COL) == null ? "" : row.get(UOM_COL).trim();
                    Key key = new Key(goodsId, normalizeUom(uom));
                    into.merge(key, toDecimal(row.get(qtyCol)), BigDecimal::add);
                    uomLabels.putIfAbsent(key, uom);
                }
            }
        });
    }

    private String recordedReason(DocHeader head) {
        DocAttr attr = docAttrRepository.findByDocHeaderIdAndFieldKey(head.getDocHeaderId(), DIFF_REASON_ATTR);
        return attr == null || ValidationUtils.isBlank(attr.getValue()) ? null : attr.getValue();
    }

    private static boolean isExport(DocHeader head) {
        return head != null && AppConstants.Direction.EXPORT.equals(head.getDirection());
    }

    /** Khoá ghép ĐVT: bỏ khoảng trắng, không phân biệt hoa/thường (quyet-dinh-xuat-giao-nhiem-vu.md §6.3 "Khóa ghép dòng"). */
    private static String normalizeUom(String uom) {
        return uom == null ? "" : uom.trim().toUpperCase(Locale.ROOT);
    }

    private static Set<String> codes(String csv) {
        return csv == null ? Set.of() : Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .map(String::toUpperCase)
                .collect(Collectors.toSet());
    }

    private static Long toLong(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Long.valueOf(value.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Ô số rỗng hoặc sai định dạng tính là 0 — không chặn Kết thúc vì một ô nhập lỗi. */
    private static BigDecimal toDecimal(String value) {
        if (value == null || value.isBlank()) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            return BigDecimal.ZERO;
        }
    }

    /** Mặt hàng + ĐVT — không cộng gộp số lượng khác ĐVT (quyet-dinh-xuat-giao-nhiem-vu.md §5.3). */
    record Key(Long goodsId, String uom) {
        Key {
            Objects.requireNonNull(goodsId);
        }
    }
}
