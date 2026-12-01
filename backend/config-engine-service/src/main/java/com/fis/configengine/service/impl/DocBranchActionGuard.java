package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Khoá thao tác trên chứng từ ĐÃ LƯU của một nhánh (Xóa · Gửi duyệt · Phê duyệt · Từ chối) theo 2 luật bật theo chiều ở
 * AP_DOMAIN {@code IMPORT_BRANCH_RULE} ({@link DocBranchKinds#onFor}, VALUE = chiều áp):
 * <ul>
 *   <li>{@link DocBranchKinds.Rule#FINISHED_BRANCH_READ_ONLY} — nhánh đã Kết thúc ⇒ chỉ xem, trừ loại lập sau mốc Kết thúc
 *   ({@code finish-exempt-doc-types}, Báo cáo kết quả) — quyet-dinh-xuat-giao-nhiem-vu.md §6.3;</li>
 *   <li>{@link DocBranchKinds.Rule#OVERDUE_BRANCH_READ_ONLY} — QĐ của nhánh quá hạn thực hiện ⇒ chỉ xem, kể cả Báo cáo kết
 *   quả; nhánh đã Hoàn thành không tính quá hạn — §6.4 (28/10/2026).</li>
 * </ul>
 * FE đã ẩn nút khi mở từ cây; lớp này chặn cả khi gọi từ danh sách / Việc của tôi / đường dẫn thẳng. Lưu (thêm / sửa) chặn ở
 * {@link DocDecisionBranchGuard} — chứng từ chưa lưu chưa có liên kết để đi theo.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocBranchActionGuard {

    private final DocBranchKinds branchKinds;
    private final DocBranchCancelLock branchCancelLock;
    private final DocExecutionStatusService executionStatus;
    private final DocDeadlineService deadline;
    private final DocBasisLinks basisLinks;
    private final DocHeaderRepository docHeaderRepository;
    private final MessageHelper messageHelper;

    /** Chặn thao tác trên {@code doc} khi nhánh của nó đã Kết thúc hoặc quá hạn (theo luật đang bật cho chiều của nó). */
    public void requireActionAllowed(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null) {
            return;
        }
        requireNotFinished(doc);
        requireNotOverdue(doc);
    }

    private void requireNotFinished(DocHeader doc) {
        if (!branchKinds.onFor(DocBranchKinds.Rule.FINISHED_BRANCH_READ_ONLY, doc.getDirection())
                || executionStatus.isFinishExempt(doc.getDocTypeCode())) {
            return;
        }
        branchCancelLock.finishedBranchDecision(doc).ifPresent(decision -> {
            log.warn("Chặn thao tác trên {} (id={}): nhánh của {} đã Kết thúc", doc.getDocNo(), doc.getDocHeaderId(),
                    decision.getDocNo());
            throw new ValidationException(messageHelper.getMessage("businessMinutes.branch.finishedReadOnly",
                    Objects.toString(decision.getDocNo(), "#" + decision.getDocHeaderId())));
        });
    }

    private void requireNotOverdue(DocHeader doc) {
        if (!branchKinds.onFor(DocBranchKinds.Rule.OVERDUE_BRANCH_READ_ONLY, doc.getDirection())) {
            return;
        }
        for (DocHeader decision : decisionsOf(doc)) {
            deadline.requireNotOverdue(decision.getDocHeaderId(),
                    AppConstants.ExecutionStatus.COMPLETED.equals(executionStatus.statusOf(decision)));
        }
    }

    /** Chính nó khi là Quyết định có Trạng thái thực hiện; không thì các Quyết định nó căn cứ (DECISION). */
    private List<DocHeader> decisionsOf(DocHeader doc) {
        if (executionStatus.appliesTo(doc.getDocTypeCode())) {
            return List.of(doc);
        }
        return DataScopeContext.runUnscoped(() -> {
            List<DocHeader> found = new ArrayList<>();
            for (Long parentId : basisLinks.parentIds(doc.getDocHeaderId())) {
                Optional<DocHeader> parent = docHeaderRepository.findActiveById(parentId);
                parent.filter(p -> executionStatus.appliesTo(p.getDocTypeCode())).ifPresent(found::add);
            }
            return found;
        });
    }
}
