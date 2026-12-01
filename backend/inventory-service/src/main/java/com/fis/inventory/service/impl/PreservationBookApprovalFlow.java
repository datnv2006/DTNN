package com.fis.inventory.service.impl;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.resolve.SignerPlanService;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.constants.AppConstants;
import com.fis.inventory.dto.PreservationBookDto;
import com.fis.inventory.entity.PreservationBook;
import com.fis.inventory.service.DocumentService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Luồng duyệt trang bìa Sổ theo dõi bảo quản — như quy trình nhập/xuất (hanx chốt 17/10/2026):
 * <ul>
 *   <li>Gửi duyệt TRONG hệ thống: đóng băng PDF từ mẫu M05-HD rồi chạy {@link ApprovalEngine} — 4 chân ký, mỗi cấp
 *       ký chồng lên PDF, đủ 4 chữ ký mới Đã duyệt;</li>
 *   <li>Gửi duyệt BÊN NGOÀI: bắt buộc Số văn bản + Ngày phê duyệt + file scan đã ký ⇒ Đã duyệt ngay.</li>
 * </ul>
 * Sổ đã trình TRƯỚC 17/10 (Chờ duyệt, không có {@code CURRENT_FILE_KEY}, không có instance Flowable) vẫn Phê duyệt /
 * Từ chối được theo cách cũ để không treo dữ liệu đang chạy.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PreservationBookApprovalFlow {

    /** Vai ghi dòng Từ chối khi sổ không có bước Flowable (sổ trình trước 17/10). */
    private static final String LEGACY_REJECT_ROLE = "APPROVER";

    private final ApprovalEngine approvalEngine;
    private final SignerPlanService signerPlanService;
    private final TaskFacadeService taskFacadeService;
    private final PreservationApprovalAdapter adapter;
    private final PreservationBookDocumentService documents;
    private final DocumentService documentService;
    private final PreservationExternalScanValidator scanValidator;
    private final MessageHelper messageHelper;

    public void submitInternal(PreservationBook entity, Supplier<PreservationBookDto> book) {
        // So-bao-quan.md 28/10: người lập ký NGAY chân của mình khi gửi duyệt trong hệ thống ⇒ phải có chân ký trên bìa sổ;
        // kiểm TRƯỚC khi đóng băng PDF / start Flowable để lỗi không để lại instance hay file mồ côi.
        requireOwnSignatureLeg(entity);
        entity.setSignSubmitMode(PreservationApprovalAdapter.SUBMIT_INTERNAL);
        entity.setExtApprovalNo(null);
        entity.setExtApprovalDate(null);
        // Chốt bản đưa đi duyệt — cũng là fileKey đầu vào của bước ký PDF đầu tiên.
        entity.setCurrentFileKey(documents.freeze(book.get()));
        ApprovalOutcome outcome = approvalEngine.submit(adapter.target(entity), adapter.processVariables(entity));
        adapter.apply(entity, outcome);
    }

    /**
     * Người lập (người đang bấm Gửi duyệt) phải được giao ÍT NHẤT MỘT trong 4 chân ký của bìa sổ — mặc định theo vai × kho,
     * hoặc người được chọn thay ở popup chọn người ký ({@link SignerPlanService.StepPlan#chosenUsername()} ưu tiên hơn).
     * Không có chân nào ⇒ lỗi "Không gửi duyệt được", sổ giữ nguyên Dự thảo.
     *
     * <p>⚠ Bước đầu của quy trình ký TUẦN TỰ (Thủ kho → Trưởng điểm kho → …): engine chỉ ký luôn các bước MỞ ĐẦU giao cho người
     * lập; chân của người lập nằm sau một chân của người khác thì vẫn do họ ký ở lượt Phê duyệt tới lượt mình.</p>
     */
    private void requireOwnSignatureLeg(PreservationBook entity) {
        String initiator = adapter.target(entity).getInitiator();
        SignerPlanService.SignerPlan plan = signerPlanService.plan(adapter.target(entity),
                adapter.processVariables(entity));
        boolean hasLeg = initiator != null && plan.steps().stream()
                .map(step -> step.chosenUsername() != null ? step.chosenUsername() : step.defaultUsername())
                .anyMatch(initiator::equalsIgnoreCase);
        if (!hasLeg) {
            log.info("Sổ {}: người lập {} không có chân ký nào trên bìa sổ — chặn Gửi duyệt", entity.getBookId(), initiator);
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.submit.noOwnSignature"));
        }
    }

    /** Sau Gửi duyệt ký trong hệ thống: SIM bật và người gửi có bước ký mở trên sổ ⇒ FE mở màn Ký số SIM. */
    public boolean simSignRequired(PreservationBook entity) {
        return isPendingInternal(entity) && approvalEngine.simSignRequired(adapter.target(entity));
    }

    public void submitExternal(PreservationBook entity, PreservationBookDto dto) {
        if (ValidationUtils.isNullOrBlank(dto.getExtApprovalNo()) || dto.getExtApprovalDate() == null) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.submit.externalRequired"));
        }
        if (CollectionUtils.isEmpty(dto.getDocumentIds())) {
            throw new ValidationException(
                    messageHelper.getMessage("preservationBook.validation.submit.externalFileRequired"));
        }
        scanValidator.requireUsable(entity.getBookId(), dto.getDocumentIds());
        entity.setSignSubmitMode(PreservationApprovalAdapter.SUBMIT_EXTERNAL);
        entity.setExtApprovalNo(dto.getExtApprovalNo().trim());
        entity.setExtApprovalDate(dto.getExtApprovalDate());
        entity.setCurrentFileKey(null);
        for (Long documentId : dto.getDocumentIds()) {
            documentService.linkDocumentToObject(documentId, PreservationApprovalAdapter.OWNER_TABLE,
                    entity.getBookId(), AppConstants.DocLinkRole.EXTERNAL_APPROVAL);
        }
        adapter.apply(entity, new ApprovalOutcome(ApprovalOutcome.State.APPROVED, null, null, List.of()));
    }

    /**
     * Phê duyệt = ký số bước đang giao cho người đang đăng nhập (bắt buộc mã PIN như nhập/xuất — chỉ kiểm không rỗng).
     *
     * @return cảnh báo của engine (vd chưa giao được bước kế), null nếu không có
     */
    public String approve(PreservationBook entity, String pin) {
        if (ValidationUtils.isNullOrBlank(pin)) {
            throw new ValidationException(messageHelper.getMessage("preservationBook.validation.approve.pinRequired"));
        }
        requirePending(entity, "preservationBook.validation.approve.invalidStatus");
        if (!isPendingInternal(entity)) {
            log.info("Phê duyệt sổ {} trình trước luồng ký 4 bước — duyệt thẳng như cũ", entity.getBookId());
            adapter.apply(entity, new ApprovalOutcome(ApprovalOutcome.State.APPROVED, null, null, List.of()));
            return null;
        }
        ApprovalOutcome outcome = approvalEngine.approve(adapter.target(entity));
        adapter.apply(entity, outcome);
        return outcome.warning();
    }

    /**
     * Tên chân ký người đăng nhập sắp ký (= tên bước BPMN đang giao cho họ, bỏ tiền tố "KT.") — FE báo "Đã ghi nhận ký số
     * của <chân ký>." khi sổ chưa đủ 4 chân (So-bao-quan.md, popup Phê duyệt — Ký số). Gọi TRƯỚC {@link #approve}; sổ
     * trình trước luồng 4 bước hoặc bpm lỗi ⇒ null (FE báo câu chung).
     */
    public String callerStepName(PreservationBook entity) {
        if (!isPendingInternal(entity)) {
            return null;
        }
        String username = CoreUtils.getUsername();
        try {
            List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(adapter.target(entity).businessKey());
            return tasks.stream()
                    .filter(t -> username != null && username.equalsIgnoreCase(t.getAssignee()))
                    .map(TaskViewDto::getName)
                    .filter(name -> name != null && !name.isBlank())
                    .map(name -> name.trim().replaceFirst("(?i)^KT\\.\\s*", ""))
                    .findFirst().orElse(null);
        } catch (RuntimeException e) {
            log.warn("Không lấy được bước ký đang chờ của sổ {}: {}", entity.getBookId(), e.getMessage());
            return null;
        }
    }

    /** Từ chối: lý do bắt buộc (kiểm ở service), ghi dòng {@code DOC_SIGNATURE} REJECTED, kết thúc bước Flowable. */
    public void reject(PreservationBook entity, String reason) {
        requirePending(entity, "preservationBook.validation.reject.invalidStatus");
        ApprovalOutcome outcome = isPendingInternal(entity)
                ? approvalEngine.reject(adapter.target(entity), reason)
                : approvalEngine.recordRejection(adapter.target(entity), LEGACY_REJECT_ROLE, reason);
        adapter.apply(entity, outcome);
    }

    /** Popup chọn người ký: 4 bước + người mặc định (người giữ vai ở kho của sổ) + người chọn được. */
    public SignerPlanService.SignerPlan plan(PreservationBook entity) {
        return signerPlanService.plan(adapter.target(entity), adapter.processVariables(entity));
    }

    /** Lưu người ký thay theo bước ({@code stepKey → username}); trống / trùng mặc định = bỏ chọn. */
    public SignerPlanService.SignerPlan saveSigners(PreservationBook entity, Map<String, String> choices) {
        return signerPlanService.save(adapter.target(entity), adapter.processVariables(entity), choices,
                CoreUtils.getUsername());
    }

    /**
     * Cờ {@code canSign} — FE chỉ hiện Phê duyệt / Từ chối khi cờ bật:
     * <ul>
     *   <li>sổ trình TRƯỚC 17/10 (Chờ duyệt, không có file ký, không có bước Flowable) ⇒ bật như cũ, để không treo;</li>
     *   <li>1 sổ (màn chi tiết): task đang mở của sổ; bước chưa ai nhận (lượt ký trước giao lỗi) thì giao lại rồi xét —
     *       như {@code DocSignPermission.canSign};</li>
     *   <li>danh sách: 1 lần gọi bpm cho cả trang.</li>
     * </ul>
     * bpm lỗi thì chỉ ẩn nút ký, không làm hỏng màn.
     */
    public void markCanSign(List<PreservationBookDto> rows, Collection<PreservationBook> entities) {
        Map<Long, PreservationBook> byId = new HashMap<>();
        entities.forEach(e -> byId.put(e.getBookId(), e));
        List<PreservationBook> pendingInternal = new ArrayList<>();
        for (PreservationBookDto row : rows) {
            PreservationBook entity = byId.get(row.getId());
            if (entity == null) {
                continue;
            }
            row.setCanSign(isLegacyPending(entity));
            if (isPendingInternal(entity)) {
                pendingInternal.add(entity);
            }
        }
        if (pendingInternal.isEmpty()) {
            return;
        }
        String username = CoreUtils.getUsername();
        try {
            Set<Long> signable = pendingInternal.size() == 1 && rows.size() == 1
                    ? signableAfterReassign(pendingInternal.get(0), username)
                    : approvalEngine.signableOwnerIds(PreservationApprovalAdapter.OWNER_TABLE, username);
            rows.forEach(row -> {
                if (pendingInternal.stream().anyMatch(e -> e.getBookId().equals(row.getId()))) {
                    row.setCanSign(signable.contains(row.getId()));
                }
            });
        } catch (RuntimeException e) {
            log.warn("Không lấy được task đang chờ ký sổ của {}: {}", username, e.getMessage());
        }
    }

    private Set<Long> signableAfterReassign(PreservationBook entity, String username) {
        String businessKey = adapter.target(entity).businessKey();
        List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(businessKey);
        if (tasks.stream().anyMatch(t -> t.getAssignee() == null || t.getAssignee().isBlank())) {
            try {
                approvalEngine.assignStalled(adapter.target(entity));
                tasks = taskFacadeService.activeTasksByBusinessKey(businessKey);
            } catch (RuntimeException e) {
                log.warn("Chưa giao lại được bước đang chờ của sổ {}: {}", entity.getBookId(), e.getMessage());
            }
        }
        boolean mine = username != null && tasks.stream().anyMatch(t -> username.equalsIgnoreCase(t.getAssignee()));
        return mine ? Set.of(entity.getBookId()) : Set.of();
    }

    /** Sổ trình TRƯỚC luồng 4 bước: Chờ duyệt, không gửi ngoài, chưa từng đóng băng file ký. */
    private static boolean isLegacyPending(PreservationBook entity) {
        return PreservationApprovalAdapter.STATUS_PENDING.equals(entity.getApprovalStatus())
                && !PreservationApprovalAdapter.SUBMIT_EXTERNAL.equals(entity.getSignSubmitMode())
                && entity.getCurrentFileKey() == null;
    }

    private void requirePending(PreservationBook entity, String messageKey) {
        if (!PreservationApprovalAdapter.STATUS_PENDING.equals(entity.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage(messageKey));
        }
    }

    private static boolean isPendingInternal(PreservationBook entity) {
        return PreservationApprovalAdapter.isPendingInternal(entity.getApprovalStatus(), entity.getSignSubmitMode(),
                entity.getCurrentFileKey());
    }

}
