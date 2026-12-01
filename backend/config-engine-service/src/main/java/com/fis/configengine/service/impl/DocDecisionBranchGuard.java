package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.fis.configengine.constants.AppConstants.ExecutionStatus.DECISION_LINK_TYPE;

/** Chặn lưu chứng từ gắn Quyết định (vai DECISION) của Chi cục khác với kho trên chứng từ. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocDecisionBranchGuard {

    private final DocFieldLinkSync fieldLinkSync;
    private final DocBranchScope branchScope;
    private final DocExecutionStatusService executionStatus;
    private final DocDeadlineService deadline;
    private final MessageHelper messageHelper;
    private final DocStocktakeReportGuard stocktakeReportGuard;
    private final DocBranchKinds branchKinds;

    /**
     * Mỗi trường liên kết vai DECISION: Chi cục của Quyết định đích phải giao với Chi cục của chứng từ. Một trong hai
     * bên không suy ra được Chi cục (vd QĐ cấp Nhà nước/Bộ, chứng từ không có ô kho) thì bỏ qua — không chặn oan.
     * Lệch thì cây Tiến trình không hiện chứng từ ở nhánh nào (đo 13/10: BBNTBQ 716 kho Rịa gắn QĐ Chi cục HCM).
     *
     * @param selfId id chứng từ đang sửa (không tự trỏ chính nó); null khi tạo mới
     */
    public void validate(String docTypeCode, String direction, Map<String, String> attrs,
                         Map<String, List<Map<String, String>>> grids, String docNo, Long selfId) {
        // BC kiểm kê: mọi BB kiểm kê của nhà kho đã Đã duyệt (0-thiet-ke-tong-quan.md §3.5.2)
        stocktakeReportGuard.validate(docTypeCode, direction, attrs, selfId);
        // BB kiểm kê: nhánh đã có BC kiểm kê Chờ duyệt / Đã duyệt thì không lập thêm (vòng 8 Q9)
        stocktakeReportGuard.requireNoReportYet(docTypeCode, direction, attrs, grids, docNo, selfId);
        Map<String, String> links = fieldLinkSync.linkValues(docTypeCode, direction, attrs, DECISION_LINK_TYPE);
        if (links.isEmpty()) {
            return;
        }
        Set<Long> own = branchScope.branchesOf(attrs, grids, docNo);
        requireBranchFinished(docTypeCode, direction, links, own, selfId);
        requireBranchNotFinished(docTypeCode, direction, links, own, selfId);
        requireNotOverdue(direction, links, selfId);
        if (own.isEmpty()) {
            return;
        }
        links.forEach((label, decisionNo) -> {
            Optional<DocHeader> target = fieldLinkSync.findTargetDoc(direction, decisionNo, selfId);
            Set<Long> targetBranches = target.map(branchScope::branchesOf)
                    .orElseGet(() -> branchScope.branchesOf(Map.of(), Map.of(), decisionNo));
            if (!targetBranches.isEmpty() && Collections.disjoint(own, targetBranches)) {
                log.warn("Chặn lưu {}: {} {} thuộc Chi cục {} khác Chi cục của chứng từ {}", docNo, label, decisionNo,
                        targetBranches, own);
                throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.link.otherBranch",
                        label, decisionNo, branchScope.warehouseNames(targetBranches),
                        branchScope.warehouseNames(own)));
            }
        });
    }

    /**
     * Xuất (BR9b): QĐ nhánh đã quá hạn thực hiện thì không thêm / sửa chứng từ của nhánh. Nhánh đã Hoàn thành không tính
     * quá hạn (Báo cáo kết quả vẫn lập được sau Kết thúc).
     */
    private void requireNotOverdue(String direction, Map<String, String> links, Long selfId) {
        if (!AppConstants.Direction.EXPORT.equals(direction)) {
            return;
        }
        links.values().forEach(decisionNo -> fieldLinkSync.findTargetDoc(direction, decisionNo, selfId)
                .filter(target -> executionStatus.appliesTo(target.getDocTypeCode()))
                .ifPresent(target -> deadline.requireNotOverdue(target.getDocHeaderId(),
                        AppConstants.ExecutionStatus.COMPLETED.equals(executionStatus.statusOf(target)))));
    }

    /**
     * Luật {@link DocBranchKinds.Rule#FINISHED_BRANCH_READ_ONLY} (bật theo chiều): nhánh đã Kết thúc thì không thêm / sửa
     * chứng từ của nhánh — kể cả gọi API thẳng (quyet-dinh-xuat-giao-nhiem-vu.md §6.3 "toàn nhánh chuyển sang chỉ xem").
     * Loại lập sau mốc Kết thúc ({@code finish-exempt-doc-types}, Báo cáo kết quả) không bị chặn.
     */
    private void requireBranchNotFinished(String docTypeCode, String direction, Map<String, String> links, Set<Long> own,
                                          Long selfId) {
        if (!branchKinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, direction)
                || executionStatus.isFinishExempt(docTypeCode)) {
            return;
        }
        links.values().forEach(decisionNo -> fieldLinkSync.findTargetDoc(direction, decisionNo, selfId)
                .filter(target -> executionStatus.appliesTo(target.getDocTypeCode()))
                .filter(target -> executionStatus.finishedFor(target, own))
                .ifPresent(target -> {
                    throw new ValidationException(messageHelper.getMessage("businessMinutes.branch.finishedReadOnly",
                            decisionNo));
                }));
    }

    /**
     * Chứng từ lập sau mốc Kết thúc ({@code DOC_EXECUTION_CONFIG.finish-exempt-doc-types}, vd Báo cáo kết quả — chiều nhập):
     * Quyết định liên kết phải đã Kết thúc nhập hàng cho nhánh của chứng từ (bao-cao-ket-qua.md).
     */
    private void requireBranchFinished(String docTypeCode, String direction, Map<String, String> links, Set<Long> own,
                                       Long selfId) {
        if (!AppConstants.Direction.IMPORT.equals(direction) || !executionStatus.isFinishExempt(docTypeCode)) {
            return;
        }
        links.values().forEach(decisionNo -> fieldLinkSync.findTargetDoc(direction, decisionNo, selfId)
                .filter(target -> executionStatus.appliesTo(target.getDocTypeCode()))
                .filter(target -> !executionStatus.finishedFor(target, own))
                .ifPresent(target -> {
                    throw new ValidationException(messageHelper.getMessage(
                            "businessMinutes.validation.afterFinish.notFinished", decisionNo));
                }));
    }
}
