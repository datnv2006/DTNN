package com.fis.report.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignFlow;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.ReportQualityRepository;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ký số SIM cho bản báo cáo ({@code REPORT_INSTANCE}) — phần chung của 2 màn: báo cáo thường
 * ({@link ReportInstanceSimSignFlow}) và báo cáo chất lượng ({@link QualityReportSimSignFlow}). Khác nhau ở cách nạp bản
 * trong phạm vi người gọi và cấp đơn vị lập; {@link #complete} đi qua {@link ReportApprovalService#approveSimSigned}
 * (cùng đường Phê duyệt cũ).
 */
abstract class AbstractReportSimSignFlow implements SimSignFlow {

    /** Bản báo cáo đã nạp + cấp đơn vị lập của quy trình ({@code null} = báo cáo thường, quy trình theo cấu hình). */
    record Loaded(ReportInstance instance, String level) {
    }

    protected final ReportApprovalService approvalService;
    protected final ApprovalEngine approvalEngine;
    protected final SignatureStore signatureStore;
    protected final ReportQualityRepository lockRepository;

    protected AbstractReportSimSignFlow(ReportApprovalService approvalService, ApprovalEngine approvalEngine,
                                        SignatureStore signatureStore, ReportQualityRepository lockRepository) {
        this.approvalService = approvalService;
        this.approvalEngine = approvalEngine;
        this.signatureStore = signatureStore;
        this.lockRepository = lockRepository;
    }

    /** Nạp bản trong phạm vi + quyền của luồng; không có / ngoài phạm vi ⇒ 404. */
    protected abstract Loaded load(Long id);

    /** Như {@link #load} nhưng KHOÁ dòng tới hết transaction. */
    protected abstract Loaded loadForUpdate(Long id);

    @Override
    public String ownerTable() {
        return ReportApprovalService.OWNER_TABLE;
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignContext prepare(Long id) {
        Loaded loaded = load(id);
        requirePending(loaded.instance());
        ApprovalTarget target = approvalService.simTarget(loaded.instance(), loaded.level());
        ApprovalEngine.Step step = approvalEngine.currentStep(target);
        return new SimSignContext(target, step.stepKey(), step.stepName());
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignSaved current(Long id, String maGiaoDich) {
        return saved(load(id).instance(), maGiaoDich);
    }

    @Override
    @Transactional
    public SimSignSaved complete(Long id, String expectedSourceRef, String signedFileKey, String extRef,
                                 String certSerial) {
        Loaded loaded = loadForUpdate(id);
        // Hai lần lưu cùng mã giao dịch đến đồng thời: người sau thấy EXT_REF của người trước ⇒ trả bản đã lưu.
        if (signatureStore.hasExtRef(ownerTable(), id, extRef)) {
            return saved(loaded.instance(), extRef);
        }
        requirePending(loaded.instance());
        ReportInstance updated = approvalService.approveSimSigned(id, loaded.level(), expectedSourceRef, signedFileKey, extRef,
                certSerial);
        return saved(updated, extRef);
    }

    protected ReportInstance lock(Long id) {
        try {
            return lockRepository.findByIdForUpdate(id).orElseThrow(() -> notFound(id));
        } catch (PessimisticLockingFailureException e) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_LOCKED", "qualityReport.status.changed");
        }
    }

    protected static SimSignException notFound(Long id) {
        return new SimSignException(HttpStatus.NOT_FOUND, "NOT_FOUND", "reportInstance.notFound", id);
    }

    private static void requirePending(ReportInstance instance) {
        if (!ApprovalStatus.PENDING.equals(instance.getApprovalStatus())) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_SIGNABLE", "approval.sim.notSignable");
        }
    }

    private static SimSignSaved saved(ReportInstance instance, String extRef) {
        String state = ApprovalStatus.APPROVED.equals(instance.getApprovalStatus())
                ? ApprovalOutcome.State.APPROVED.name() : ApprovalOutcome.State.PENDING.name();
        return new SimSignSaved(extRef, state, null, instance.getCurrentFileKey());
    }
}
