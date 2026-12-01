package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocDecisionTreeDto;
import com.fis.configengine.dto.DocFinishCheckDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.service.DocConfiguredAccessService;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Bắt đầu / Kết thúc / Mở lại thực hiện của biên bản và kiểm quyền ghi bản ghi — tách khỏi {@link DocHeaderServiceImpl}.
 * Không có {@code @Transactional} riêng: chạy trong giao dịch của method public gọi vào; nạp / lưu bản ghi và ghi log ở lớp gọi.
 */
@Service
@RequiredArgsConstructor
public class DocHeaderExecutionFlow {

    private final MessageHelper messageHelper;
    private final DocWorkflowSupport workflow;
    private final DocConfiguredAccessService access;
    private final DocExecutionStatusService executionStatus;
    private final DocDeadlineService deadlineService;
    private final DocImportQuotaService importQuota;
    private final DocExportFinishService exportFinish;
    private final DocDecisionTreeService decisionTreeService;
    private final DocBranchScope branchScope;

    /** Kết thúc nhập/xuất hàng (toàn QĐ hoặc một Chi cục); lớp gọi lưu bản ghi sau đó. */
    void finish(DocHeader entity, String reason, Long branchUnitId) {
        if (branchUnitId != null) {
            // Nhánh chưa có QĐ Chi cục (QĐ lập ở Quản lý văn bản): ghi Kết thúc của Chi cục trên QĐ sinh nhánh
            requireBranchWritable(entity, branchUnitId);
            executionStatus.requireBranchFinishable(entity, branchUnitId, gridBranchIds(entity));
            executionStatus.finishBranch(entity, branchUnitId,
                    importQuota.reasonIfShortForBranch(entity, branchUnitId, reason));
            return;
        }
        requireWritable(entity);
        if (AppConstants.Direction.EXPORT.equals(entity.getDirection())) {
            // BR9b: nhánh quá hạn chỉ xem — không Kết thúc được khi chưa được gia hạn
            deadlineService.requireNotOverdue(entity.getDocHeaderId(),
                    AppConstants.ExecutionStatus.COMPLETED.equals(executionStatus.statusOf(entity)));
        }
        executionStatus.finish(entity);
        // Sau finish: trạng thái và chứng từ Chờ duyệt báo trước; thiếu lý do thì cả giao dịch (kể cả mốc Kết thúc) rollback
        importQuota.requireReasonIfShort(entity, reason);
        // Xuất: đối chiếu SL giao với PXK Đã duyệt theo mặt hàng + ĐVT, lệch thì bắt buộc Lý do chênh lệch (QĐ nhập: bỏ qua)
        exportFinish.requireReasonIfDifferent(entity, reason);
    }

    void reopen(DocHeader entity) {
        requireWritable(entity);
        executionStatus.reopen(entity);
    }

    DocFinishCheckDto check(DocHeader entity, Long branchUnitId) {
        if (branchUnitId == null && AppConstants.Direction.EXPORT.equals(entity.getDirection())) {
            return exportFinish.check(entity);
        }
        DocFinishCheckDto check = branchUnitId != null ? importQuota.checkBranch(entity, branchUnitId) : importQuota.check(entity);
        if (check != null && AppConstants.Direction.IMPORT.equals(entity.getDirection())) {
            check.setBlockedReason(finishBlockedReason(entity, branchUnitId));
        }
        return check;
    }

    /** Câu chặn Kết thúc nhập hàng (cùng các kiểm tra của {@link #finish}, không ghi gì); null = Kết thúc được. */
    private String finishBlockedReason(DocHeader entity, Long branchUnitId) {
        try {
            if (branchUnitId != null) {
                executionStatus.requireBranchFinishable(entity, branchUnitId, gridBranchIds(entity));
            } else {
                executionStatus.requireFinishable(entity);
            }
            return null;
        } catch (ValidationException e) {
            return e.getMessage();
        }
    }

    /** Cây quyết định của chứng từ kèm hạn thực hiện. */
    DocDecisionTreeDto tree(DocHeader entity) {
        DocDecisionTreeDto tree = decisionTreeService.build(entity);
        deadlineService.annotate(tree, entity.getDirection());
        return tree;
    }

    /** Bắt đầu thực hiện một nhánh; lớp gọi lưu bản ghi rồi dựng cây bằng {@link #tree}. */
    void startBranch(DocHeader anchor, Long branchUnitId) {
        if (AppConstants.Direction.EXPORT.equals(anchor.getDirection())) {
            // Xuất: QĐ cấp Chi cục là nhánh — mở bộ hồ sơ trên chính nó, không theo Chi cục trong lưới
            if (!decisionTreeService.isBranchHead(anchor)) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.execution.start.exportNotBranch"));
            }
            requireWritable(anchor);
            deadlineService.requireNotOverdue(anchor.getDocHeaderId(),
                    AppConstants.ExecutionStatus.COMPLETED.equals(executionStatus.statusOf(anchor)));
            executionStatus.openExportBranch(anchor);
        } else if (decisionTreeService.isSelfBranchHead(anchor)) {
            // QĐ Chi cục tự phát sinh đứng gốc (ĐCNB Chi cục, kiểm kê): ⊕ xác nhận ghi trên chính QĐ (§4.3.2)
            requireWritable(anchor);
            executionStatus.startSelfBranch(anchor, branchUnitId, decisionTreeService.selfBranchUnit(anchor));
        } else {
            requireBranchWritable(anchor, branchUnitId);
            executionStatus.startBranch(anchor, branchUnitId, gridBranchIds(anchor));
        }
    }

    /** QĐ xuất quá hạn thực hiện thì không xóa (quyet-dinh-xuat-giao-nhiem-vu.md §4.1: bật popup Quá hạn thực hiện). */
    void requireNotOverdueOnDelete(DocHeader existing) {
        if (AppConstants.Direction.EXPORT.equals(existing.getDirection()) && executionStatus.appliesTo(existing.getDocTypeCode())) {
            deadlineService.requireNotOverdue(existing.getDocHeaderId(),
                    AppConstants.ExecutionStatus.COMPLETED.equals(executionStatus.statusOf(existing)));
        }
    }

    /** Chi cục được giao = cột Chi cục trong lưới của QĐ sinh nhánh (toàn vẹn dữ liệu — không lọc theo quyền người xem). */
    private Set<Long> gridBranchIds(DocHeader anchor) {
        return DataScopeContext.runUnscoped(() -> branchScope.gridValues(
                workflow.getGridAttrs(anchor.getDocHeaderId()), DocBranchScope.BRANCH_COL));
    }

    void requireWritable(DocHeader entity) {
        access.requireRecord(entity.getDocTypeCode(), DocConfiguredAccessService.context(entity, workflow.getAttrs(entity)),
                workflow.getGridAttrs(entity.getDocHeaderId()), true);
    }

    /** Bắt đầu/Kết thúc theo Chi cục: chỉ xét quyền ghi trên dòng lưới của đúng Chi cục đó, không phải bất kỳ dòng nào. */
    private void requireBranchWritable(DocHeader anchor, Long branchUnitId) {
        String branch = branchUnitId == null ? null : branchUnitId.toString();
        Map<String, List<Map<String, String>>> branchRows = new LinkedHashMap<>();
        workflow.getGridAttrs(anchor.getDocHeaderId()).forEach((grid, rows) -> branchRows.put(grid,
                rows == null ? List.of() : rows.stream()
                        .filter(row -> isBranchRow(row, branch))
                        .toList()));
        access.requireRecord(anchor.getDocTypeCode(), DocConfiguredAccessService.context(anchor, workflow.getAttrs(anchor)),
                branchRows, true);
    }

    private static boolean isBranchRow(Map<String, String> row, String branch) {
        String value = row.get(DocBranchScope.BRANCH_COL);
        return branch != null && value != null && branch.equals(value.trim());
    }
}
