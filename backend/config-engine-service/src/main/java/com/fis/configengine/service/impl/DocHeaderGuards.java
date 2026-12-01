package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Các luật chặn của biên bản (khoá Hủy theo nhánh, nhánh chỉ xem, một BB kiểm kê / ngăn, QĐ liên kết đúng Chi cục,
 * văn bản thay thế) — tách khỏi {@link DocHeaderServiceImpl}. Không có {@code @Transactional} riêng: chạy trong giao dịch của lớp gọi.
 */
@Service
@RequiredArgsConstructor
public class DocHeaderGuards {

    private final DocWorkflowSupport workflow;
    private final DocBranchCancelLock branchCancelLock;
    /** Nhánh đã Kết thúc / quá hạn ⇒ chỉ xem (luật theo chiều ở AP_DOMAIN); null khi dựng tay trong test. */
    private final DocBranchActionGuard branchActionGuard;
    private final DocStocktakeUniqueGuard stocktakeUniqueGuard;
    private final DocDecisionBranchGuard decisionBranchGuard;
    private final DocReplacementGuard replacementGuard;

    /** Nhánh Chi cục đã Kết thúc nhập hàng: không hủy được chứng từ nào của nhánh (quy-uoc-ql-nk.md §4). */
    void requireNotLocked(DocHeader entity) {
        branchCancelLock.requireNotLocked(entity);
    }

    void requireExternalApprover(DocHeader entity) {
        branchCancelLock.requireExternalApprover(entity, workflow.getAttrs(entity));
    }

    /** Người duy nhất được Hủy bản Đã duyệt chiều nhập (cùng luật với {@code cancel}); null = không giới hạn theo người. */
    String cancelUser(DocHeader entity) {
        if (!AppConstants.ApprovalStatus.APPROVED.equals(entity.getApprovalStatus())
                || !AppConstants.Direction.IMPORT.equals(entity.getDirection())) {
            return null;
        }
        String external = branchCancelLock.externalApprover(entity, workflow.getAttrs(entity));
        return external != null ? external : workflow.lastSigner(entity.getDocHeaderId());
    }

    Set<Long> lockedIds(Collection<DocHeader> docs, Map<Long, String> knownStatus) {
        return branchCancelLock.lockedIds(docs, knownStatus);
    }

    /**
     * Cờ khoá Hủy cho FE: chỉ tính với bản Hủy được về trạng thái (Đã duyệt / Chờ duyệt) — nhánh đã Kết thúc nhập hàng thì
     * true (quy-uoc-ql-nk.md §4); xuất khi bật {@code EXPORT_CANCEL_LOCK_AFTER_FINISH}. Không áp thì false.
     */
    boolean cancelLocked(DocHeader entity) {
        if (entity == null || !(AppConstants.ApprovalStatus.APPROVED.equals(entity.getApprovalStatus())
                || AppConstants.ApprovalStatus.PENDING.equals(entity.getApprovalStatus()))) {
            return false;
        }
        if (signedByExtSystem(entity)) {
            return true;
        }
        return branchCancelLock.appliesTo(entity) && branchCancelLock.locked(entity);
    }

    /** Chứng từ đã gửi hệ thống thứ 3 ký ({@code SIGN_SUBMIT_MODE = EXT_SYSTEM}): Hủy làm ở hệ thống đó. */
    static boolean signedByExtSystem(DocHeader entity) {
        return AppConstants.SignSubmitMode.EXT_SYSTEM.equals(entity.getSignSubmitMode());
    }

    /** {@link DocBranchActionGuard#requireActionAllowed} khi có (null khi dựng tay trong test). */
    void requireBranchActionAllowed(DocHeader entity) {
        if (branchActionGuard != null) {
            branchActionGuard.requireActionAllowed(entity);
        }
    }

    /** Chốt BA 5.1: mỗi Ngăn/Lô 1 BB kiểm kê trong một QĐ kiểm kê. */
    void requireOneStocktakePerWarehouse(String docTypeCode, String direction, Map<String, String> attrs,
                                         Long selfId) {
        if (stocktakeUniqueGuard != null) {
            stocktakeUniqueGuard.requireOnePerWarehouse(docTypeCode, direction, attrs, selfId);
        }
    }

    /** Tạo mới: QĐ liên kết phải thuộc Chi cục của chứng từ. */
    void validateDecisionBranch(String docTypeCode, String direction, Map<String, String> attrs,
                                Map<String, List<Map<String, String>>> grids, String docNo, Long selfId) {
        decisionBranchGuard.validate(docTypeCode, direction, attrs, grids, docNo, selfId);
    }

    /**
     * QĐ liên kết phải thuộc Chi cục của chứng từ đang sửa. Lưới cũng upsert theo khoá lưới (lưới không gửi giữ dòng
     * cũ) ⇒ kiểm trên bản đã gộp.
     */
    void validateDecisionBranch(DocHeader existing, DocHeaderDto dto, Map<String, String> mergedAttrs) {
        Map<String, List<Map<String, String>>> mergedGrids =
                new LinkedHashMap<>(workflow.getGridAttrs(existing.getDocHeaderId()));
        if (dto.getGridAttrs() != null) {
            mergedGrids.putAll(dto.getGridAttrs());
        }
        String docNo = dto.getDocNo() != null && !dto.getDocNo().isBlank() ? dto.getDocNo() : existing.getDocNo();
        decisionBranchGuard.validate(existing.getDocTypeCode(), existing.getDirection(), mergedAttrs, mergedGrids,
                docNo, existing.getDocHeaderId());
    }

    /** Văn bản thay thế: đã có bản Đã duyệt cùng khoá ghép nhánh thì phải chọn Văn bản bị thay thế. */
    void validateReplacementOnSave(String docTypeCode, String direction, Long selfId, Map<String, String> attrs) {
        if (replacementGuard != null) {
            replacementGuard.validateSave(docTypeCode, direction, selfId, attrs);
        }
    }

    /** Một văn bản còn hiệu lực cho mỗi nhánh: chưa chọn Văn bản bị thay thế / còn bản Chờ duyệt cùng khoá ⇒ chặn. */
    void validateReplacementOnSubmit(DocHeader entity, Map<String, String> attrs) {
        if (replacementGuard != null) {
            replacementGuard.validateSubmit(entity, attrs);
        }
    }
}
