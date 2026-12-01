package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Khoá Hủy chứng từ nhập hàng khi nhánh Chi cục đã Kết thúc nhập hàng (quy-uoc-ql-nk.md §4: lúc Kết thúc đã đối chiếu chỉ
 * tiêu ↔ đã nhập; hủy sau đó làm số đã nhập đổi trong khi nhánh vẫn Hoàn thành).
 *
 * <p>Chứng từ lập sau mốc Kết thúc ({@code DOC_EXECUTION_CONFIG.finish-exempt-doc-types}, vd Báo cáo kết quả) không bị khoá: nó
 * chỉ lập được khi nhánh đã Kết thúc và không đổi số đã nhập.</p>
 */
@Component
@RequiredArgsConstructor
public class DocBranchCancelLock {

    private final DocExecutionStatusService executionStatus;
    private final DocBasisLinks basisLinks;
    private final DocBranchScope branchScope;
    private final DocHeaderRepository docHeaderRepository;
    private final MessageHelper messageHelper;

    /** Luật nhánh nhập bật theo AP_DOMAIN (Hủy chứng từ duyệt ngoài); null khi dựng tay trong test = tắt. */
    private DocBranchKinds branchKinds;

    @Autowired(required = false)
    void setBranchKinds(DocBranchKinds branchKinds) {
        this.branchKinds = branchKinds;
    }

    /**
     * Chứng từ nhập duyệt bên ngoài (vòng 8 Q8, quy-uoc-ql-nk.md:87 — {@code CANCEL_EXTERNAL_BY_UPDATER}): chỉ tài khoản đã
     * cập nhật kết quả duyệt ngoài (khoá hệ thống {@code EXT_APPROVAL_UPDATED_BY}) được Hủy. Dữ liệu cũ chưa ghi người cập
     * nhật thì không giới hạn thêm. {@code attrs} = DOC_ATTR của chứng từ.
     */
    public void requireExternalApprover(DocHeader doc, Map<String, String> attrs) {
        String updater = externalApprover(doc, attrs);
        if (updater != null && !updater.equalsIgnoreCase(CoreUtils.getUsername())) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.cancel.notExternalApprover", updater));
        }
    }

    /** Người được Hủy chứng từ duyệt ngoài khi luật bật; null = không giới hạn (luật tắt / không duyệt ngoài / dữ liệu cũ). */
    public String externalApprover(DocHeader doc, Map<String, String> attrs) {
        if (doc == null || branchKinds == null || !AppConstants.Direction.IMPORT.equals(doc.getDirection())
                || !AppConstants.SignSubmitMode.EXTERNAL.equals(doc.getSignSubmitMode())
                || !branchKinds.on(DocBranchKinds.Rule.CANCEL_EXTERNAL_BY_UPDATER)) {
            return null;
        }
        String updater = attrs == null ? null : attrs.get(AppConstants.ExecutionStatus.EXT_APPROVED_BY_ATTR);
        return updater == null || updater.isBlank() ? null : updater.trim();
    }

    /** Chứng từ thuộc nhánh đã Kết thúc nhập hàng — không Hủy được. */
    public boolean locked(DocHeader doc) {
        return finishedDecision(doc, null, new Lookups()).isPresent();
    }

    /** Ném lỗi khi {@link #locked}: thông báo nêu Quyết định của nhánh đã Kết thúc. */
    public void requireNotLocked(DocHeader doc) {
        finishedDecision(doc, null, new Lookups()).ifPresent(decision -> {
            throw new ValidationException(messageHelper.getMessage(
                    AppConstants.Direction.EXPORT.equals(doc.getDirection())
                            ? "businessMinutes.cancel.branchFinishedExport" : "businessMinutes.cancel.branchFinished",
                    Objects.toString(decision.getDocNo(), "#" + decision.getDocHeaderId())));
        });
    }

    /**
     * Chiều áp khoá Hủy sau Kết thúc: nhập luôn; xuất khi bật {@code EXPORT_CANCEL_LOCK_AFTER_FINISH} (AP_DOMAIN
     * {@code IMPORT_BRANCH_RULE}) — xuat-hang/0-thiet-ke-tong-quan.md §4.5: nhánh đã Kết thúc chỉ xem, ẩn Hủy.
     */
    public boolean appliesTo(DocHeader doc) {
        if (doc == null) {
            return false;
        }
        if (AppConstants.Direction.IMPORT.equals(doc.getDirection())) {
            return true;
        }
        return AppConstants.Direction.EXPORT.equals(doc.getDirection()) && branchKinds != null
                && branchKinds.on(DocBranchKinds.Rule.EXPORT_CANCEL_LOCK_AFTER_FINISH);
    }

    /**
     * Cờ khoá Hủy cho cả trang danh sách — cùng luật {@link #locked}, nhưng chỉ xét bản Hủy được về trạng thái (Đã duyệt /
     * Chờ duyệt chiều nhập), dùng lại Trạng thái thực hiện đã tính của dòng ({@code knownStatus}: docHeaderId → mã) và đọc
     * mỗi Quyết định cha một lần cho mọi dòng chung cha. Chi cục của chứng từ chỉ tra khi QĐ cha có mốc Kết thúc.
     *
     * @return id các dòng bị khoá Hủy
     */
    public Set<Long> lockedIds(Collection<DocHeader> docs, Map<Long, String> knownStatus) {
        Set<Long> locked = new HashSet<>();
        Lookups lookups = new Lookups();
        for (DocHeader doc : docs) {
            if (cancellableStatus(doc) && finishedDecision(doc, knownStatus, lookups).isPresent()) {
                locked.add(doc.getDocHeaderId());
            }
        }
        return locked;
    }

    /** Bản Hủy được về trạng thái: chiều nhập, Đã duyệt hoặc Chờ duyệt. */
    public static boolean cancellable(DocHeader doc) {
        return doc != null && AppConstants.Direction.IMPORT.equals(doc.getDirection())
                && (AppConstants.ApprovalStatus.APPROVED.equals(doc.getApprovalStatus())
                || AppConstants.ApprovalStatus.PENDING.equals(doc.getApprovalStatus()));
    }

    /** Như {@link #cancellable} nhưng theo chiều áp khoá ({@link #appliesTo}). */
    private boolean cancellableStatus(DocHeader doc) {
        return appliesTo(doc) && (AppConstants.ApprovalStatus.APPROVED.equals(doc.getApprovalStatus())
                || AppConstants.ApprovalStatus.PENDING.equals(doc.getApprovalStatus()));
    }

    /** Đọc dùng chung trong một lượt: QĐ cha theo id, mốc Kết thúc theo id QĐ cha. */
    private static final class Lookups {
        private final Map<Long, Optional<DocHeader>> parents = new HashMap<>();
        private final Map<Long, DocExecutionStatusService.FinishMark> marks = new HashMap<>();
    }

    /**
     * Quyết định (chính nó hoặc QĐ của nhánh mà chứng từ liên kết DECISION) đã Kết thúc cho nhánh của chứng từ.
     * {@code knownStatus} (có thể null) = Trạng thái thực hiện đã tính của Quyết định.
     */
    private Optional<DocHeader> finishedDecision(DocHeader doc, Map<Long, String> knownStatus, Lookups lookups) {
        if (doc == null || doc.getDocHeaderId() == null || !appliesTo(doc)
                || executionStatus.isFinishExempt(doc.getDocTypeCode())) {
            return Optional.empty();
        }
        return finishedOf(doc, knownStatus, lookups);
    }

    /**
     * Quyết định của nhánh mà {@code doc} thuộc về đã Kết thúc — không xét luật khoá Hủy ({@link #appliesTo}) hay loại lập
     * sau mốc Kết thúc; người gọi tự xét ({@link DocBranchActionGuard}).
     */
    public Optional<DocHeader> finishedBranchDecision(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null) {
            return Optional.empty();
        }
        return finishedOf(doc, null, new Lookups());
    }

    private Optional<DocHeader> finishedOf(DocHeader doc, Map<Long, String> knownStatus, Lookups lookups) {
        if (executionStatus.appliesTo(doc.getDocTypeCode())) {
            String status = knownStatus == null ? null : knownStatus.get(doc.getDocHeaderId());
            if (status == null) {
                status = executionStatus.statusOf(doc);
            }
            return AppConstants.ExecutionStatus.COMPLETED.equals(status) ? Optional.of(doc) : Optional.empty();
        }
        return DataScopeContext.runUnscoped(() -> finishedByParents(doc, lookups));
    }

    private Optional<DocHeader> finishedByParents(DocHeader doc, Lookups lookups) {
        AtomicReference<Set<Long>> own = new AtomicReference<>();
        for (Long parentId : basisLinks.parentIds(doc.getDocHeaderId())) {
            Optional<DocHeader> finished = finishedParent(doc, parentId, lookups, own);
            if (finished.isPresent()) {
                return finished;
            }
        }
        return Optional.empty();
    }

    private Optional<DocHeader> finishedParent(DocHeader doc, Long parentId, Lookups lookups,
                                               AtomicReference<Set<Long>> own) {
        Optional<DocHeader> parent = lookups.parents.computeIfAbsent(parentId, docHeaderRepository::findActiveById);
        if (parent.isEmpty() || !executionStatus.appliesTo(parent.get().getDocTypeCode())) {
            return Optional.empty();
        }
        DocExecutionStatusService.FinishMark mark = lookups.marks.computeIfAbsent(parentId,
                id -> executionStatus.finishMark(parent.get()));
        if (mark.completed()) {
            return parent;
        }
        if (mark.none()) {
            return Optional.empty();
        }
        if (own.get() == null) {
            own.set(branchScope.branchesOf(doc));
        }
        return mark.covers(own.get()) ? parent : Optional.empty();
    }
}
