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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.SHORTFALL_REASON_ATTR;

/**
 * Kết thúc nhập hàng của nhánh Chi cục: đối chiếu tổng thực nhập trên Phiếu nhập kho Đã duyệt của nhánh với chỉ tiêu
 * giao cho Chi cục đó theo hình thức (qd-nhap-hang.md § Kết thúc nhập hàng, chốt BA 4.1). Nhập thiếu thì bắt buộc Lý do,
 * ghi vào QĐ đầu nhánh. Nhánh không có chỉ tiêu (kiểm kê) không đối chiếu. Mọi truy vấn bỏ phạm vi quyền: toàn vẹn dữ liệu.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocImportQuotaService {

    private static final int MAX_NODES = 200;
    private static final int REASON_MAX_LENGTH = 1000;
    private static final String GOODS_COL = "GOODS_ID";
    private static final String QUOTA_QTY_COL = "DOC_QTY";
    private static final String ACTUAL_QTY_COL = "ACTUAL_QTY";
    private static final String UOM_COL = "UOM";

    private final DocHeaderRepository docHeaderRepository;
    private final DocExecutionConfig exec;
    private final DocAttrRepository docAttrRepository;
    private final DocAttrService docAttrService;
    private final GoodsRepository goodsRepository;
    private final DocWorkflowSupport workflow;
    private final DocBranchScope branchScope;
    private final DocExecutionStatusService executionStatus;
    private final MessageHelper messageHelper;
    private final DocReplacementResolver replacement;
    private final DocBasisLinks basisLinks;

    /** Lưới chỉ tiêu (cột Chi cục hoặc điểm kho + Số lượng) trên QĐ cấp trên của nhánh, cách nhau dấu phẩy. */
    private String quotaGridKeys() {
        return exec.text("quota-grid-keys");
    }

    /** Loại chứng từ tính vào "Đã nhập" (Phiếu nhập kho), cách nhau dấu phẩy. */
    private String receiptDocTypes() {
        return exec.text("receipt-doc-types");
    }

    /** Kết quả đối chiếu cho popup Kết thúc — không ghi gì. */
    public DocFinishCheckDto check(DocHeader head) {
        return DataScopeContext.runUnscoped(() -> DocFinishCheckDto.builder()
                .shortfalls(shortfalls(head))
                .reason(recordedReason(head))
                .build());
    }

    /**
     * Gọi trong giao dịch Kết thúc nhập hàng: nhập thiếu mà không có lý do thì chặn; có thì ghi lý do vào QĐ đầu nhánh.
     * Nhập đủ thì bỏ qua lý do client gửi.
     */
    public void requireReasonIfShort(DocHeader head, String reason) {
        List<DocFinishCheckDto.Line> lines = DataScopeContext.runUnscoped(() -> shortfalls(head));
        String trimmed = validReason(lines, reason);
        if (trimmed == null) {
            return;
        }
        docAttrService.upsertAttrs(head.getDocHeaderId(), Map.of(SHORTFALL_REASON_ATTR, trimmed));
        log.info("Kết thúc nhập hàng thiếu chỉ tiêu: docHeaderId={}, số mặt hàng thiếu={}", head.getDocHeaderId(),
                lines.size());
    }

    /**
     * Nhánh chưa có QĐ Chi cục (QĐ lập ở Quản lý văn bản) — đối chiếu chỉ tiêu của Chi cục {@code branchId} trên chính QĐ
     * sinh nhánh, thực nhập là Phiếu nhập kho Đã duyệt dưới QĐ đó thuộc Chi cục. Không ghi gì.
     */
    public DocFinishCheckDto checkBranch(DocHeader anchor, Long branchId) {
        return DataScopeContext.runUnscoped(() -> {
            DocExecutionStatusService.BranchFinish done = executionStatus.finishedBranches(executionStatus.branchAttrs(anchor))
                    .get(String.valueOf(branchId));
            return DocFinishCheckDto.builder()
                    .shortfalls(branchShortfalls(anchor, branchId))
                    .reason(done == null ? null : done.reason())
                    .build();
        });
    }

    /** Như {@link #requireReasonIfShort} cho nhánh không có QĐ Chi cục: trả lý do đã kiểm (null khi nhập đủ). */
    public String reasonIfShortForBranch(DocHeader anchor, Long branchId, String reason) {
        return validReason(DataScopeContext.runUnscoped(() -> branchShortfalls(anchor, branchId)), reason);
    }

    /** Nhập thiếu thì lý do bắt buộc, tối đa {@link #REASON_MAX_LENGTH} ký tự; nhập đủ thì bỏ qua lý do (trả null). */
    private String validReason(List<DocFinishCheckDto.Line> lines, String reason) {
        if (lines.isEmpty()) {
            return null;
        }
        String trimmed = reason == null ? "" : reason.trim();
        if (trimmed.isEmpty()) {
            String goods = lines.stream().map(DocFinishCheckDto.Line::getGoodsName).collect(Collectors.joining(", "));
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.execution.finish.shortfallReasonRequired", goods));
        }
        if (trimmed.length() > REASON_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage(
                    "businessMinutes.execution.finish.shortfallReasonTooLong", String.valueOf(REASON_MAX_LENGTH)));
        }
        return trimmed;
    }

    private String recordedReason(DocHeader head) {
        DocAttr attr = docAttrRepository.findByDocHeaderIdAndFieldKey(head.getDocHeaderId(), SHORTFALL_REASON_ATTR);
        return attr == null || ValidationUtils.isBlank(attr.getValue()) ? null : attr.getValue();
    }

    private List<DocFinishCheckDto.Line> shortfalls(DocHeader head) {
        if (!AppConstants.Direction.IMPORT.equals(head.getDirection())) {
            return List.of();
        }
        Long branchId = branchScope.branchesOf(head).stream().findFirst().orElse(null);
        if (branchId == null) {
            return List.of();
        }
        Map<Long, String> uoms = new HashMap<>();
        Map<Long, BigDecimal> quota = quotaOf(parentDecisions(head, branchId), branchId, uoms);
        if (quota.isEmpty()) {
            quota = quotaOf(List.of(head), branchId, uoms);
        }
        return lines(quota, uoms, importedQty(head.getDocHeaderId(), null));
    }

    private List<DocFinishCheckDto.Line> branchShortfalls(DocHeader anchor, Long branchId) {
        if (!AppConstants.Direction.IMPORT.equals(anchor.getDirection()) || branchId == null) {
            return List.of();
        }
        // Thay QĐ Cục: Chi cục nhập tiếp trên nhánh cũ, chỉ tiêu đối chiếu lấy theo QĐ Cục mới (BA chốt vòng 7)
        DocHeader quotaSource = replacement.newestVersionWithBranch(anchor, branchId);
        Map<Long, String> uoms = new HashMap<>();
        return lines(quotaOf(List.of(quotaSource), branchId, uoms), uoms,
                importedQty(anchor.getDocHeaderId(), branchId));
    }

    /** Chỉ tiêu theo mặt hàng của Chi cục {@code branchId} trên các QĐ {@code quotaSources}. */
    private Map<Long, BigDecimal> quotaOf(List<DocHeader> quotaSources, Long branchId, Map<Long, String> uoms) {
        Map<Long, BigDecimal> quota = new LinkedHashMap<>();
        for (DocHeader source : quotaSources) {
            addQuota(source, branchId, quota, uoms);
        }
        return quota;
    }

    /** Mặt hàng còn thiếu: chỉ tiêu {@code quota} trừ thực nhập. */
    private List<DocFinishCheckDto.Line> lines(Map<Long, BigDecimal> quota, Map<Long, String> uoms,
                                               Map<Long, BigDecimal> imported) {
        if (quota.isEmpty()) {
            return List.of();
        }
        Map<Long, String> names = goodsRepository.findAllById(quota.keySet()).stream()
                .collect(Collectors.toMap(Goods::getGoodsId, Goods::getGoodsName, (a, b) -> a));
        List<DocFinishCheckDto.Line> lines = new ArrayList<>();
        quota.forEach((goodsId, target) -> {
            BigDecimal done = imported.getOrDefault(goodsId, BigDecimal.ZERO);
            BigDecimal missing = target.subtract(done);
            if (missing.signum() > 0) {
                lines.add(DocFinishCheckDto.Line.builder()
                        .goodsId(goodsId)
                        .goodsName(names.getOrDefault(goodsId, String.valueOf(goodsId)))
                        .uom(uoms.get(goodsId))
                        .quota(target)
                        .imported(done)
                        .missing(missing)
                        .build());
            }
        });
        return lines;
    }

    /**
     * QĐ cấp trên của QĐ đầu nhánh (liên kết DECISION / Số văn bản căn cứ), còn hiệu lực; QĐ cấp trên đã bị thay thế thì
     * lấy bản thay thế; có bản QĐ Cục mới hơn mang Chi cục {@code branchId} thì lấy bản mới (BA chốt vòng 7).
     */
    private List<DocHeader> parentDecisions(DocHeader head, Long branchId) {
        List<Long> ids = basisLinks.parentIds(head.getDocHeaderId()).stream()
                .map(replacement::effectiveId)
                .distinct()
                .toList();
        return activeDecisions(ids).stream()
                .map(parent -> replacement.newestVersionWithBranch(parent, branchId))
                .distinct()
                .toList();
    }

    /**
     * Cộng chỉ tiêu theo mặt hàng: dòng lưới chỉ tiêu thuộc Chi cục {@code branchId}, bỏ dòng Đi của lưới điều chuyển
     * (nhánh nhập chỉ nhận dòng Đến).
     */
    private void addQuota(DocHeader parent, Long branchId, Map<Long, BigDecimal> quota, Map<Long, String> uoms) {
        Set<String> gridKeys = codes(quotaGridKeys());
        workflow.getGridAttrs(parent.getDocHeaderId()).forEach((gridKey, rows) -> {
            if (rows == null || gridKey == null || !gridKeys.contains(gridKey.toUpperCase())) {
                return;
            }
            for (Map<String, String> row : rows) {
                Long goodsId = toLong(row.get(GOODS_COL));
                if (goodsId != null && branchScope.isIncomingRow(row) && branchId.equals(rowBranch(row))) {
                    quota.merge(goodsId, toDecimal(row.get(QUOTA_QTY_COL)), BigDecimal::add);
                    uoms.putIfAbsent(goodsId, row.get(UOM_COL));
                }
            }
        });
    }

    /** Chi cục của dòng: cột Chi cục; lưới theo điểm kho (QĐ điều chuyển nội bộ) thì Chi cục cha của điểm kho. */
    private Long rowBranch(Map<String, String> row) {
        Long branch = toLong(row.get(DocBranchScope.BRANCH_COL));
        if (branch != null) {
            return branch;
        }
        Long warehouseId = toLong(row.get(DocBranchScope.WAREHOUSE_COL));
        return warehouseId == null ? null : branchScope.branchAncestor(warehouseId);
    }

    /**
     * Tổng thực nhập theo mặt hàng của Phiếu nhập kho Đã duyệt dưới {@code headId} (thẳng hoặc qua QĐ con);
     * {@code branchId} khác null thì chỉ tính chứng từ thuộc Chi cục đó (QĐ sinh nhánh chung nhiều Chi cục).
     */
    private Map<Long, BigDecimal> importedQty(Long headId, Long branchId) {
        Map<Long, BigDecimal> imported = new HashMap<>();
        Set<String> receiptTypes = codes(receiptDocTypes());
        Set<Long> visited = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>(List.of(headId));
        while (!queue.isEmpty() && visited.size() < MAX_NODES) {
            Long current = queue.poll();
            if (!visited.add(current)) {
                continue;
            }
            List<DocHeader> children = activeChildren(current);
            if (branchId != null) {
                children = children.stream().filter(c -> branchScope.branchesOf(c).contains(branchId)).toList();
            }
            for (DocHeader child : children) {
                if (executionStatus.appliesTo(child.getDocTypeCode())) {
                    queue.add(child.getDocHeaderId());
                } else if (isApprovedReceipt(child, receiptTypes)) {
                    addActualQty(child.getDocHeaderId(), imported);
                }
            }
        }
        return imported;
    }

    private static boolean isApprovedReceipt(DocHeader h, Set<String> receiptTypes) {
        return h.getDocTypeCode() != null && receiptTypes.contains(h.getDocTypeCode().trim().toUpperCase())
                && AppConstants.ApprovalStatus.APPROVED.equals(h.getApprovalStatus());
    }

    private void addActualQty(Long docHeaderId, Map<Long, BigDecimal> imported) {
        workflow.getGridAttrs(docHeaderId).values().stream()
                .filter(Objects::nonNull)
                .flatMap(List::stream)
                .forEach(row -> {
                    Long goodsId = toLong(row.get(GOODS_COL));
                    if (goodsId != null) {
                        imported.merge(goodsId, toDecimal(row.get(ACTUAL_QTY_COL)), BigDecimal::add);
                    }
                });
    }

    /** Chứng từ trỏ DECISION tới {@code id} hoặc tới các bản {@code id} thay thế. */
    private List<DocHeader> activeChildren(Long id) {
        return replacement.decisionChildren(id);
    }

    private List<DocHeader> activeDecisions(List<Long> ids) {
        return ids.isEmpty() ? List.of() : docHeaderRepository.findAllById(ids).stream()
                .filter(h -> AppConstants.Status.isActive(h.getStatus()))
                .filter(h -> executionStatus.appliesTo(h.getDocTypeCode()))
                .toList();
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
}
