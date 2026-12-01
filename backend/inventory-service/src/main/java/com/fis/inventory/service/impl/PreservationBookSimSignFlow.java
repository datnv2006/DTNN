package com.fis.inventory.service.impl;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignFlow;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.repository.PreservationBookRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * Ký số SIM cho trang bìa Sổ theo dõi bảo quản: phần riêng của luồng, bước mạng + kiểm bản ký ở {@code SimSignService}
 * (fis-approval). {@link #complete} đi CÙNG đường {@code PreservationBookServiceImpl#approve} (khoá dòng → engine →
 * {@code adapter.apply} → lưu) cho sổ đang chờ ký trong hệ thống; sổ trình trước 17/10 (không có bước Flowable) không có
 * gì để ký SIM nên bị chặn 409.
 */
@Component
@RequiredArgsConstructor
public class PreservationBookSimSignFlow implements SimSignFlow {

    private final PreservationBookRepository bookRepository;
    private final PreservationApprovalAdapter adapter;
    private final ApprovalEngine approvalEngine;
    private final SignatureStore signatureStore;

    @Override
    public String ownerTable() {
        return PreservationApprovalAdapter.OWNER_TABLE;
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignContext prepare(Long id) {
        PreservationBook book = bookRepository.findById(id).orElseThrow(PreservationBookSimSignFlow::notFound);
        requireSignable(book);
        ApprovalTarget target = adapter.target(book);
        ApprovalEngine.Step step = approvalEngine.currentStep(target);
        return new SimSignContext(target, step.stepKey(), step.stepName());
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignSaved current(Long id, String maGiaoDich) {
        return saved(bookRepository.findById(id).orElseThrow(PreservationBookSimSignFlow::notFound), maGiaoDich);
    }

    @Override
    @Transactional
    public SimSignSaved complete(Long id, String expectedSourceRef, String signedFileKey, String extRef,
                                 String certSerial) {
        PreservationBook book;
        try {
            book = bookRepository.findByIdForUpdate(id).orElseThrow(PreservationBookSimSignFlow::notFound);
        } catch (PessimisticLockingFailureException e) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_LOCKED", "preservationBook.validation.approve.invalidStatus");
        }
        // Hai lần lưu cùng mã giao dịch đến đồng thời: người sau thấy EXT_REF của người trước ⇒ trả bản đã lưu.
        if (signatureStore.hasExtRef(ownerTable(), id, extRef)) {
            return saved(book, extRef);
        }
        requireSignable(book);
        ApprovalOutcome outcome = approvalEngine.approveWithSignedFile(adapter.target(book), expectedSourceRef, signedFileKey,
                extRef, certSerial);
        adapter.apply(book, outcome);
        book.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        book.setUpdatedBy(CoreUtils.getUsername());
        bookRepository.save(book);
        return new SimSignSaved(extRef, outcome.state().name(), outcome.warning(), book.getCurrentFileKey());
    }

    private static void requireSignable(PreservationBook book) {
        if (!PreservationApprovalAdapter.isPendingInternal(book.getApprovalStatus(), book.getSignSubmitMode(),
                book.getCurrentFileKey())) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_SIGNABLE", "approval.sim.notSignable");
        }
    }

    private static SimSignSaved saved(PreservationBook book, String extRef) {
        String state = PreservationApprovalAdapter.STATUS_APPROVED.equals(book.getApprovalStatus())
                ? ApprovalOutcome.State.APPROVED.name() : ApprovalOutcome.State.PENDING.name();
        return new SimSignSaved(extRef, state, null, book.getCurrentFileKey());
    }

    private static SimSignException notFound() {
        return new SimSignException(HttpStatus.NOT_FOUND, "NOT_FOUND", "preservationBook.notFound");
    }
}
