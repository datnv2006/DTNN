package com.fis.configengine.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.sim.SimSignFlow;
import com.fis.approval.sim.SimSignSaved;
import com.fis.approval.store.SignatureStore;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.DocTypePolicyService;
import com.fis.configengine.service.StockPostingService;
import com.fis.core.util.CoreUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Ký số SIM cho chứng từ động ({@code DOC_HEADER}): phần riêng của luồng, còn bước mạng + kiểm bản ký ở
 * {@code SimSignService} (fis-approval). {@link #complete} đi CÙNG đường với {@code DocHeaderServiceImpl#approve}
 * (khoá dòng → engine → {@code adapter.apply} → đồng bộ sổ kho → lưu), chỉ khác là file đã ký có sẵn.
 */
@Component
@RequiredArgsConstructor
public class DocSimSignFlow implements SimSignFlow {

    private static final String NOT_FOUND = "businessMinutes.notFound";

    private final DocHeaderRepository repo;
    private final DocApprovalEngineAdapter adapter;
    private final ApprovalEngine approvalEngine;
    private final SignatureStore signatureStore;
    private final StockPostingService stockPostingService;
    private final DocTypePolicyService docTypePolicyService;
    private final DocApprovalMethodService approvalMethods;
    /** Nhánh quá hạn / đã Kết thúc ⇒ không ký duyệt (luật theo chiều); null khi dựng tay trong test. */
    private com.fis.configengine.service.impl.DocBranchActionGuard branchActionGuard;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setBranchActionGuard(com.fis.configengine.service.impl.DocBranchActionGuard branchActionGuard) {
        this.branchActionGuard = branchActionGuard;
    }

    @Override
    public String ownerTable() {
        return AppConstants.DocOwnerTable.DOC_HEADER;
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignContext prepare(Long id) {
        DocHeader entity = repo.findActiveById(id).orElseThrow(DocSimSignFlow::notFound);
        requireSignable(entity);
        requireBranchActionAllowed(entity);
        ApprovalTarget target = target(entity);
        ApprovalEngine.Step step = approvalEngine.currentStep(target);
        return new SimSignContext(target, step.stepKey(), step.stepName());
    }

    @Override
    @Transactional(readOnly = true)
    public SimSignSaved current(Long id, String maGiaoDich) {
        DocHeader entity = repo.findActiveById(id).orElseThrow(DocSimSignFlow::notFound);
        return saved(entity, maGiaoDich, null);
    }

    @Override
    @Transactional
    public SimSignSaved complete(Long id, String expectedSourceRef, String signedFileKey, String extRef,
                                 String certSerial) {
        DocHeader entity;
        try {
            entity = repo.findByIdForUpdate(id).orElseThrow(DocSimSignFlow::notFound);
        } catch (PessimisticLockingFailureException e) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_LOCKED", "businessMinutes.locked");
        }
        // Hai lần lưu cùng mã giao dịch đến đồng thời: người sau thấy EXT_REF của người trước ⇒ trả bản đã lưu.
        if (signatureStore.hasExtRef(ownerTable(), id, extRef)) {
            return saved(entity, extRef, null);
        }
        requireSignable(entity);
        requireBranchActionAllowed(entity);
        ApprovalOutcome outcome = approvalEngine.approveWithSignedFile(target(entity), expectedSourceRef, signedFileKey, extRef,
                certSerial);
        adapter.apply(entity, outcome);
        stockPostingService.sync(entity);
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setUpdatedBy(CoreUtils.getUsername());
        repo.save(entity);
        return new SimSignSaved(extRef, outcome.state().name(), outcome.warning(), entity.getCurrentFileKey());
    }

    private void requireBranchActionAllowed(DocHeader entity) {
        if (branchActionGuard != null) {
            branchActionGuard.requireActionAllowed(entity);
        }
    }

    private ApprovalTarget target(DocHeader entity) {
        return adapter.target(entity, entity.getProcessKey(), DocChosenSigners.Mode.LENIENT);
    }

    /** Chỉ chứng từ Chờ duyệt + ký trong hệ thống mới có bước để ký; loại chứng từ chỉ-đọc ở đây thì không ký ở đây. */
    private void requireSignable(DocHeader entity) {
        if (docTypePolicyService.readOnlyRecord(entity.getDocTypeCode())) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_SIGNABLE", "businessMinutes.policy.readOnly");
        }
        if (!DocSignPermission.isPending(entity)) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NOT_SIGNABLE", "approval.sim.notSignable");
        }
        // Hình thức SIM phải thuộc danh sách của loại chứng từ (cấu hình ACTION_POLICY.approvalMethods).
        approvalMethods.requireMethod(entity, DocApprovalMethodService.SIM);
    }

    private static SimSignSaved saved(DocHeader entity, String extRef, String warning) {
        String state = AppConstants.ApprovalStatus.APPROVED.equals(entity.getApprovalStatus())
                ? ApprovalOutcome.State.APPROVED.name() : ApprovalOutcome.State.PENDING.name();
        return new SimSignSaved(extRef, state, warning, entity.getCurrentFileKey());
    }

    private static SimSignException notFound() {
        return new SimSignException(HttpStatus.NOT_FOUND, "NOT_FOUND", NOT_FOUND);
    }
}
