package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.entity.StockCard;
import com.fis.inventory.service.DocumentService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.LocalDate;
import java.util.List;

/**
 * Luồng duyệt dùng CHUNG cho Thẻ kiểm kê ({@code StockCardServiceImpl}) và Thẻ kho
 * ({@code BinCardServiceImpl}) — cùng entity {@code StockCard}, cùng state machine, khác
 * message-prefix (gọi bằng {@code messagePrefix="stockCard"} hoặc {@code "binCard"}).
 *
 * <p>KHÔNG dùng Flowable/BPM — set thẳng cột trạng thái, theo tiền lệ
 * {@code PreservationBookServiceImpl}, không theo {@code DocHeaderServiceImpl}. Không lưu mã
 * PIN. Xem docs/superpowers/specs/2026-09-28-the-kiem-ke-luong-duyet-design.md.</p>
 */
@Component
@RequiredArgsConstructor
public class StockCardWorkflowSupport {

    private final DocWorkflowSupport workflow;
    private final DocumentService documentService;
    private final MessageHelper messageHelper;

    /** Dự thảo -> Chờ duyệt (internal) hoặc Đã duyệt (external, đủ 3 trường + ít nhất 1 file). */
    public void submit(StockCard entity, String messagePrefix, String signSubmitMode,
                        String extApprovalNo, LocalDate extApprovalDate, List<Long> documentIds) {
        workflow.requireStatus(messagePrefix, entity.getApprovalStatus(), AppConstants.ApprovalStatus.DRAFT);

        if (AppConstants.SignSubmitMode.EXTERNAL.equals(signSubmitMode)) {
            if (ValidationUtils.isNullOrBlank(extApprovalNo) || extApprovalDate == null
                    || CollectionUtils.isEmpty(documentIds)) {
                throw new ValidationException(
                        messageHelper.getMessage(messagePrefix + ".validation.submit.externalRequired"));
            }
            entity.setSignSubmitMode(signSubmitMode);
            entity.setExtApprovalNo(extApprovalNo.trim());
            entity.setExtApprovalDate(extApprovalDate);
            entity.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);
            // Ngày duyệt = ngày trên văn bản duyệt bên ngoài (người dùng nhập), không phải ngày nhập vào hệ thống
            entity.setApprovedDate(extApprovalDate);
            // Duyệt ngoài không có người bấm Phê duyệt: người cập nhật kết quả duyệt vào hệ thống là người được Hủy
            // (quy-uoc-ql-nk.md §4, BA chốt vòng 8) — xem isApprover.
            entity.setApprovedBy(CoreUtils.getUsername());
            for (Long documentId : documentIds) {
                documentService.linkDocumentToObject(documentId, AppConstants.DocOwnerTable.STOCK_CARD,
                        entity.getStockCardId(), AppConstants.DocLinkRole.EXTERNAL_APPROVAL);
            }
        } else if (AppConstants.SignSubmitMode.INTERNAL.equals(signSubmitMode)) {
            entity.setSignSubmitMode(signSubmitMode);
            entity.setApprovalStatus(AppConstants.ApprovalStatus.PENDING);
        } else {
            throw new ValidationException(
                    messageHelper.getMessage(messagePrefix + ".validation.submit.signSubmitMode.required"));
        }
    }

    /**
     * Chờ duyệt -> Đã duyệt. PIN chỉ validate không rỗng, KHÔNG lưu (quy-uoc-ql-nk.md — mock ở FE). Ghi người
     * duyệt để chỉ người này được Hủy (prototype `nguoiDuyetCuoi`).
     */
    public void approve(StockCard entity, String messagePrefix, String pin) {
        workflow.requireStatus(messagePrefix, entity.getApprovalStatus(), AppConstants.ApprovalStatus.PENDING);
        if (ValidationUtils.isNullOrBlank(pin)) {
            throw new ValidationException(messageHelper.getMessage(messagePrefix + ".validation.approve.pinRequired"));
        }
        entity.setApprovalStatus(AppConstants.ApprovalStatus.APPROVED);
        entity.setApprovedDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setApprovedBy(CoreUtils.getUsername());
    }

    /** Chờ duyệt -> Từ chối. Lý do bắt buộc. Khác DocHeader: Từ chối KHÔNG cho sửa lại. */
    public void reject(StockCard entity, String messagePrefix, String reason) {
        workflow.requireStatus(messagePrefix, entity.getApprovalStatus(), AppConstants.ApprovalStatus.PENDING);
        if (ValidationUtils.isNullOrBlank(reason)) {
            throw new ValidationException(messageHelper.getMessage(messagePrefix + ".validation.reject.reasonRequired"));
        }
        entity.setApprovalStatus(AppConstants.ApprovalStatus.REJECTED);
        entity.setRejectReason(reason.trim());
        entity.setRejectedDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
    }

    /** Đã duyệt -> Đã hủy. Lý do bắt buộc. Chỉ người đã Phê duyệt gần nhất được Hủy (quy-uoc-ql-nk.md). */
    public void cancel(StockCard entity, String messagePrefix, String reason) {
        workflow.requireStatus(messagePrefix, entity.getApprovalStatus(), AppConstants.ApprovalStatus.APPROVED);
        if (!isApprover(entity, CoreUtils.getUsername())) {
            throw new ValidationException(messageHelper.getMessage(messagePrefix + ".validation.cancel.notApprover"));
        }
        if (ValidationUtils.isNullOrBlank(reason)) {
            throw new ValidationException(messageHelper.getMessage(messagePrefix + ".validation.cancel.reasonRequired"));
        }
        entity.setApprovalStatus(AppConstants.ApprovalStatus.CANCELLED);
        entity.setCancelReason(reason.trim());
        entity.setCancelledDate(LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
    }

    /** Cờ {@code cancellable} của DTO: Đã duyệt và người đang đăng nhập được Hủy. */
    public static boolean cancellable(StockCard entity) {
        return AppConstants.ApprovalStatus.APPROVED.equals(entity.getApprovalStatus())
                && isApprover(entity, CoreUtils.getUsername());
    }

    /**
     * Người được Hủy: người đã Phê duyệt gần nhất (duyệt trong hệ thống) hoặc người đã cập nhật kết quả duyệt ngoài
     * (xem submit). Chỉ thẻ duyệt TRƯỚC khi hai nhánh này ghi {@code approvedBy} mới còn rỗng — không chặn để thẻ cũ
     * vẫn hủy được.
     */
    private static boolean isApprover(StockCard entity, String username) {
        return entity.getApprovedBy() == null || entity.getApprovedBy().equalsIgnoreCase(username);
    }
}
