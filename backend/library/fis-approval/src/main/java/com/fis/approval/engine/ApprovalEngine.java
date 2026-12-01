package com.fis.approval.engine;

import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalOutcome.State;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.model.AssignedTask;
import com.fis.approval.notify.SignRequestNotifier;
import com.fis.approval.resolve.ApproverResolver;
import com.fis.approval.resolve.InitiatorStepFinder;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.approval.sign.SignRequest;
import com.fis.approval.sign.SignMode;
import com.fis.approval.sign.SignResult;
import com.fis.approval.sim.SimSignContext;
import com.fis.approval.sim.SimSignEndpoint;
import com.fis.approval.sim.SimSignException;
import com.fis.approval.store.SignatureRow;
import com.fis.approval.store.SignatureStore;
import com.fis.bpm.client.dto.StartResultDto;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.model.request.TaskSearchFilterDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.bpm.client.service.WorkflowStartService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Luồng ký duyệt dùng chung — Gửi duyệt, Phê duyệt (ký số), Từ chối. Không đọc/ghi bảng chủ: service truyền
 * {@link ApprovalTarget}, nhận {@link ApprovalOutcome} rồi tự lưu trạng thái + khoá file; {@code DOC_SIGNATURE} thì
 * engine ghi (cùng transaction với service gọi).
 *
 * <p>Quy tắc chung (hanx 08/10): chỉ người được giao task mới ký / từ chối; Gửi duyệt = người lập ký luôn những bước
 * mở đầu giao cho chính họ; Từ chối ghi dòng ký REJECTED + lý do rồi kết thúc bước với {@code approved=false}.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ApprovalEngine {

    /** Trần số task "của tôi" đọc 1 lần để tính quyền ký cho cả trang danh sách. */
    private static final int MY_TASK_LIMIT = 1000;
    /** Biến quy trình báo kết quả bước duyệt. */
    private static final String VAR_APPROVED = "approved";

    private final WorkflowStartService workflowStartService;
    private final TaskFacadeService taskFacadeService;
    private final ApproverResolver approverResolver;
    private final TaskAssigner taskAssigner;
    private final DocumentSignerRegistry signerRegistry;
    private final SignatureStore signatureStore;
    private final SignRequestNotifier notifier;
    private final ObjectProvider<SignerDirectory> signerDirectory;
    private final MessageHelper messageHelper;
    private final SimSignEndpoint simEndpoint;

    /** Chân người lập ký trước khi tới lượt ({@link ApprovalTarget#isInitiatorPresign()}); null khi dựng tay trong test. */
    private InitiatorPresign presign;

    @Autowired(required = false)
    void setPresign(InitiatorPresign presign) {
        this.presign = presign;
    }

    /**
     * Bước đang chờ người gọi ký — vai (khoá bước BPMN) và tên bước (cũng là chữ mốc dò chỗ đặt khung chữ ký).
     * {@code taskId} null = chân người lập ký trước, chưa tới lượt nên chưa có task.
     */
    public record Step(String taskId, String stepKey, String stepName) {
    }

    /** Gửi duyệt: start instance, giao bước mở đầu, người lập ký luôn bước giao cho chính họ, báo người ký kế. */
    public ApprovalOutcome submit(ApprovalTarget target, Map<String, Object> variables) {
        return submit(target, variables, ApprovalMethodPolicy.global(simEndpoint));
    }

    /** Như {@link #submit(ApprovalTarget, Map)} nhưng hình thức ký do người gọi quyết định theo từng lần. */
    public ApprovalOutcome submit(ApprovalTarget target, Map<String, Object> variables, ApprovalMethodPolicy policy) {
        String bizKey = target.businessKey();
        if (workflowStartService.existsActiveByBusinessKey(bizKey)) {
            throw error("approval.submit.alreadyActive", target.getDisplayCode());
        }
        if (target.isValidateAllSteps()) {
            approverResolver.resolveAll(target);
        }
        String initiator = target.getInitiator();
        StartResultDto started = workflowStartService.start(target.getProcessKey(), bizKey, variables);
        ApprovalOutcome out;
        try {
            String fileKey = target.getFileKey();
            List<AssignedTask> pending = new ArrayList<>();
            boolean selfSigned = false;
            // Ký SIM bật (hanx 26/10): bước của người gửi KHÔNG tự ký bằng SIGN_PDF cũ — để mở, giao cho người gửi, họ ký
            // bằng SIM ngay sau khi gửi (cờ simSignRequired cho FE). Gửi duyệt không đụng tới API ký ⇒ chạy được cả khi
            // SIGN_PDF không hoạt động.
            boolean sim = policy.deferSubmitSigning();
            for (AssignedTask t : taskAssigner.assignOpen(target)) {
                if (!sim && initiator != null && initiator.equalsIgnoreCase(t.assignee())) {
                    fileKey = signAndComplete(target.toBuilder().fileKey(fileKey).build(), t.taskId(),
                            t.taskDefKey(), t.stepName(), initiator, policy.remoteCertType());
                    selfSigned = true;
                } else {
                    pending.add(t);
                }
            }
            if (selfSigned) {
                pending.addAll(taskAssigner.assignOpen(target));
            } else if (!sim) {
                // SIM: chân ký trước ký bằng SIM ngay sau khi gửi (simSignRequired → currentStep), không ký ở đây.
                fileKey = presignAtSubmit(target.toBuilder().fileKey(fileKey).build(), initiator, policy.remoteCertType());
            }
            out = finish(target, fileKey, started.getProcessInstanceId(), skipPresigned(target, pending), initiator);
        } catch (RuntimeException e) {
            // Không để instance mồ côi: transaction của service rollback, Flowable thì phải kết thúc tay.
            try {
                workflowStartService.endByBusinessKey(bizKey, "SUBMIT_FAILED|" + e.getMessage(), null, null);
            } catch (RuntimeException endError) {
                log.error("Gửi duyệt {} lỗi và không kết thúc được instance: {}", bizKey, endError.getMessage());
            }
            throw e;
        }
        // NGOÀI try: catch phía trên kết thúc instance khi lỗi — instance đã ký đủ thì không được kết thúc lại.
        if (out.state() == State.APPROVED) {
            notifier.approved(target, null, initiator);
        }
        return out;
    }

    /**
     * Phê duyệt = ký số bước đang giao cho người dùng hiện tại, rồi giao bước kế. Bước vừa ký đã hoàn tất bên Flowable
     * (không rollback được) nên giao bước kế lỗi thì vẫn giữ chữ ký + trạng thái, trả kèm cảnh báo; bước kế được giao
     * lại ở {@link #assignStalled} khi cấu hình người ký đã sửa.
     */
    public ApprovalOutcome approve(ApprovalTarget target) {
        return approve(target, ApprovalMethodPolicy.global(simEndpoint));
    }

    /** Như {@link #approve(ApprovalTarget)} nhưng cho phép/chặn đường ký phía máy chủ theo {@code policy} của lần gọi. */
    public ApprovalOutcome approve(ApprovalTarget target, ApprovalMethodPolicy policy) {
        // Ký SIM bật thì chữ ký phải do sign-service cấp (approveWithSignedFile) — đường PIN cũ sẽ lẫn chữ ký giả.
        policy.requireLegacyApproveAllowed();
        return approveStep(target, taskForCaller(target, CoreUtils.getUsername()), (task, username) ->
                signAndComplete(target, task.getTaskId(), task.getTaskDefinitionKey(), task.getName(), username,
                        policy.remoteCertType()));
    }

    /**
     * Phê duyệt bằng bản đã ký do sign-service SIM cấp (ĐT §8.2): CÙNG đường với {@link #approve} — ghi
     * {@code DOC_SIGNATURE} (kèm {@code EXT_REF} = mã giao dịch), hoàn thành bước Flowable, giao bước kế, báo người ký —
     * chỉ khác là file đã ký có sẵn ({@code signedFileKey}, object mới service vừa ghi) thay vì gọi API ký.
     *
     * <p>Gọi DƯỚI khoá dòng của văn bản: dựng lại bước đang mở của người gọi + phiên bản file hiện hành và đòi
     * {@code sourceRef} tính lại phải đúng {@code expectedSourceRef} của giao dịch — văn bản đổi file hoặc bước đã chuyển
     * kể từ lúc cấp tài liệu ⇒ 409 {@code SIM_DOCUMENT_CHANGED}. {@code taskId} của bước vừa kiểm được dùng luôn.</p>
     *
     * @param expectedSourceRef {@code sourceRef} của giao dịch ({@link SimSignContext#sourceRefOf})
     * @param extRef            mã giao dịch ký ({@code transactionId})
     * @param certSerial        số serial chứng thư, có thể null
     */
    public ApprovalOutcome approveWithSignedFile(ApprovalTarget target, String expectedSourceRef, String signedFileKey,
                                                 String extRef, String certSerial) {
        List<TaskViewDto> open = simOpenTasks(target);
        TaskViewDto mine = callerTask(open, CoreUtils.getUsername());
        Step early = mine == null ? simPresignStep(target, open) : null;
        if (mine == null && early == null) {
            throw new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "approval.sim.notAssignee");
        }
        String stepKey = mine != null ? mine.getTaskDefinitionKey() : early.stepKey();
        if (!SimSignContext.sourceRefOf(target, stepKey).equals(expectedSourceRef)) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_DOCUMENT_CHANGED", "approval.sim.documentChanged");
        }
        if (mine == null) {
            // Chân người lập ký trước: chỉ ghi dòng ký + file, bước Flowable hoàn tất khi tới lượt (skipPresigned).
            String username = CoreUtils.getUsername();
            signatureStore.saveSignature(target.getOwnerTable(), target.getOwnerId(), signerRow(username)
                    .signRole(stepKey).signResult(SignatureRow.RESULT_SIGNED).signMode(SignMode.PDF.name())
                    .certType(SignatureRow.CERT_SIM).certificateNo(certSerial).extRef(extRef).build(), username);
            presign.mark(open, stepKey, username);
            log.info("{}: {} ký trước chân {} (SIM)", target.getDisplayCode(), username, stepKey);
            return new ApprovalOutcome(State.PENDING, signedFileKey, null, List.of());
        }
        return approveStep(target, mine, (task, username) -> {
            SignatureRow.SignatureRowBuilder row = signerRow(username).signRole(task.getTaskDefinitionKey())
                    .signResult(SignatureRow.RESULT_SIGNED).signMode(SignMode.PDF.name())
                    .certType(SignatureRow.CERT_SIM).certificateNo(certSerial).extRef(extRef);
            completeStep(target, task.getTaskId(), row.build(), username);
            return signedFileKey;
        });
    }

    /**
     * Sau Gửi duyệt: ký SIM đang bật VÀ người gọi đang có bước mở trên hồ sơ này ⇒ FE phải mở màn ký SIM ngay.
     * Không ném: bpm lỗi thì coi như không (FE vẫn vào được màn ký từ nút Ký của hồ sơ).
     */
    public boolean simSignRequired(ApprovalTarget target) {
        if (!simEndpoint.enabled()) {
            return false;
        }
        try {
            List<TaskViewDto> open = taskFacadeService.activeTasksByBusinessKey(target.businessKey());
            return callerTask(open, CoreUtils.getUsername()) != null || simPresignStep(target, open) != null;
        } catch (RuntimeException e) {
            log.warn("Không đọc được bước đang mở của {}: {}", target.getDisplayCode(), e.getMessage());
            return false;
        }
    }

    /**
     * Bước đang giao cho người gọi, cho luồng ký SIM kiểm quyền TRƯỚC khi mở màn ký: không còn bước nào mở ⇒ 409; bước
     * giao cho người khác ⇒ 403 (cùng điều kiện {@link #taskForCaller} nhưng trả đúng mã HTTP). Thông báo 403 chung
     * chung, không lộ tên bước hay người được giao.
     */
    public Step currentStep(ApprovalTarget target) {
        List<TaskViewDto> open = simOpenTasks(target);
        TaskViewDto task = callerTask(open, CoreUtils.getUsername());
        if (task != null) {
            return new Step(task.getTaskId(), task.getTaskDefinitionKey(), task.getName());
        }
        Step early = simPresignStep(target, open);
        if (early == null) {
            throw new SimSignException(HttpStatus.FORBIDDEN, "SIM_NOT_ASSIGNEE", "approval.sim.notAssignee");
        }
        return early;
    }

    private List<TaskViewDto> simOpenTasks(ApprovalTarget target) {
        List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(target.businessKey());
        if (tasks.isEmpty()) {
            throw new SimSignException(HttpStatus.CONFLICT, "SIM_NO_OPEN_STEP", "approval.task.notFound",
                    target.getDisplayCode());
        }
        return tasks;
    }

    /**
     * Chân người lập ký trước bằng SIM ngay sau Gửi duyệt (Gửi duyệt SIM không ký gì). Chỉ người lập hồ sơ
     * ({@code owner}): người được giao chân sau không được ký trước lượt.
     */
    private Step simPresignStep(ApprovalTarget target, List<TaskViewDto> open) {
        String caller = CoreUtils.getUsername();
        if (presign == null || !isOwner(target, caller)) {
            return null;
        }
        InitiatorStepFinder.Step s = presign.pending(target, caller, open);
        return s == null ? null : new Step(null, s.stepKey(), s.stepName());
    }

    /** Phần chung của Phê duyệt: {@code signer} ký + hoàn thành bước {@code task} của người gọi, giao bước kế, báo. */
    private ApprovalOutcome approveStep(ApprovalTarget target, TaskViewDto task,
                                        BiFunction<TaskViewDto, String, String> signer) {
        String username = CoreUtils.getUsername();
        String fileKey = signer.apply(task, username);
        ApprovalOutcome out;
        try {
            out = finish(target, fileKey, null, skipPresigned(target, taskAssigner.assignOpen(target)), username);
        } catch (RuntimeException e) {
            log.error("{} đã ký bước {} nhưng chưa giao được bước kế: {}", target.getDisplayCode(),
                    task.getTaskDefinitionKey(), e.getMessage());
            out = new ApprovalOutcome(State.PENDING, fileKey, null, List.of(),
                    messageHelper.getMessage("approval.assignNext.failed", e.getMessage()));
        }
        // Bước cuối chỉ báo "duyệt xong", không báo thêm "ký xong bước" — người lập không nhận 2 thông báo.
        if (out.state() == State.APPROVED) {
            notifier.approved(target, task.getName(), username);
        } else {
            notifier.stepSigned(target, task.getTaskDefinitionKey(), task.getName(), username);
        }
        return out;
    }

    /** Giao các bước đang mở chưa có người nhận (lượt Phê duyệt trước giao lỗi) rồi báo người ký. */
    public List<AssignedTask> assignStalled(ApprovalTarget target) {
        List<AssignedTask> assigned = skipPresigned(target, taskAssigner.assignOpen(target));
        String sender = CoreUtils.getUsername();
        assigned.forEach(t -> notifier.signRequested(target, t, sender));
        return assigned;
    }

    /** Từ chối hồ sơ không có bước Flowable để kết thúc: chỉ ghi dòng ký REJECTED + lý do dưới vai {@code signRole}. */
    public ApprovalOutcome recordRejection(ApprovalTarget target, String signRole, String reason) {
        if (reason == null || reason.isBlank()) {
            throw error("approval.reject.reasonRequired");
        }
        String username = CoreUtils.getUsername();
        signatureStore.saveSignature(target.getOwnerTable(), target.getOwnerId(), signerRow(username)
                .signRole(signRole)
                .signResult(SignatureRow.RESULT_REJECTED)
                .rejectReason(reason.trim())
                .build(), username);
        log.info("{} bị từ chối (không qua bước Flowable) bởi {}: {}", target.getDisplayCode(), username, reason);
        notifier.rejected(target, signRole, signRole, username, reason.trim());
        return new ApprovalOutcome(State.REJECTED, target.getFileKey(), null, List.of());
    }

    /** Từ chối bước đang giao cho người dùng hiện tại: ghi dòng ký REJECTED + lý do, kết thúc bước approved=false. */
    public ApprovalOutcome reject(ApprovalTarget target, String reason) {
        if (reason == null || reason.isBlank()) {
            throw error("approval.reject.reasonRequired");
        }
        String username = CoreUtils.getUsername();
        TaskViewDto task = taskForCaller(target, username);
        signatureStore.saveSignature(target.getOwnerTable(), target.getOwnerId(), signerRow(username)
                .signRole(task.getTaskDefinitionKey())
                .signResult(SignatureRow.RESULT_REJECTED)
                .rejectReason(reason.trim())
                .build(), username);
        taskFacadeService.complete(task.getTaskId(), Map.of(VAR_APPROVED, false, "rejectReason", reason.trim()));
        log.info("{} bị từ chối ở bước {} bởi {}: {}", target.getDisplayCode(), task.getTaskDefinitionKey(), username,
                reason);
        notifier.rejected(target, task.getTaskDefinitionKey(), task.getName(), username, reason.trim());
        return new ApprovalOutcome(State.REJECTED, target.getFileKey(), null, List.of());
    }

    /** Id các hồ sơ của {@code ownerTable} có bước đang mở giao cho {@code username} — 1 lần gọi bpm cho cả trang. */
    public Set<Long> signableOwnerIds(String ownerTable, String username) {
        Set<Long> ids = new HashSet<>();
        if (username == null || username.isBlank()) {
            return ids;
        }
        var result = taskFacadeService.searchTasks(
                TaskSearchFilterDto.builder().assignee(username).build(), 0, MY_TASK_LIMIT);
        String prefix = ownerTable + ":";
        for (TaskViewDto t : result.getContent() == null ? List.<TaskViewDto>of() : result.getContent()) {
            String key = t.getBusinessKey();
            if (key != null && key.startsWith(prefix)) {
                try {
                    ids.add(Long.valueOf(key.substring(prefix.length())));
                } catch (NumberFormatException ignored) {
                    // businessKey không đúng quy ước <BẢNG>:<id>
                }
            }
        }
        return ids;
    }

    /**
     * Task đang mở giao cho {@code username}. Bước song song mở nhiều task — lấy task của chính người này. Không có
     * task nào của họ ⇒ chặn, kể cả khi task chưa giao ai (giao luôn được làm ngay sau start / mỗi lần ký).
     */
    TaskViewDto taskForCaller(ApprovalTarget target, String username) {
        List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(target.businessKey());
        if (tasks.isEmpty()) {
            throw error("approval.task.notFound", target.getDisplayCode());
        }
        TaskViewDto mine = callerTask(tasks, username);
        if (mine == null) {
            throw error("approval.task.notAssignee", namesOf(tasks), assigneesOf(tasks));
        }
        return mine;
    }

    private static TaskViewDto callerTask(List<TaskViewDto> tasks, String username) {
        return tasks.stream()
                .filter(t -> username != null && username.equalsIgnoreCase(t.getAssignee()))
                .findFirst()
                .orElse(null);
    }

    private static String namesOf(List<TaskViewDto> tasks) {
        return tasks.stream().map(TaskViewDto::getName).collect(Collectors.joining(", "));
    }

    private static String assigneesOf(List<TaskViewDto> tasks) {
        return tasks.stream().map(t -> t.getAssignee() == null ? "-" : t.getAssignee())
                .collect(Collectors.joining(", "));
    }

    /**
     * Gửi duyệt mà người gửi không có bước mở nào: ký luôn chân đầu tiên của họ ở phía sau luồng (chỉ dòng ký + file,
     * Flowable hoàn tất bước khi tới lượt — {@link #skipPresigned}). Không có chân nào ⇒ giữ nguyên.
     */
    private String presignAtSubmit(ApprovalTarget target, String initiator, String remoteCertType) {
        if (presign == null || !target.isInitiatorPresign() || !isOwner(target, initiator)) {
            return target.getFileKey();
        }
        List<TaskViewDto> open;
        InitiatorStepFinder.Step step;
        try {
            open = taskFacadeService.activeTasksByBusinessKey(target.businessKey());
            step = presign.pending(target, initiator, open);
        } catch (RuntimeException e) {
            // Tra chân lỗi (DB/bpm) không được làm hỏng Gửi duyệt: người lập ký chân của mình khi tới lượt như cũ.
            log.warn("{}: không tra được chân người lập ký trước, ký khi tới lượt: {}", target.getDisplayCode(),
                    e.getMessage());
            return target.getFileKey();
        }
        if (step == null) {
            return target.getFileKey();
        }
        SignedStep signed = sign(target, step.stepKey(), step.stepName(), initiator, remoteCertType);
        signatureStore.saveSignature(target.getOwnerTable(), target.getOwnerId(), signed.row(), initiator);
        presign.mark(open, step.stepKey(), initiator);
        log.info("{}: người lập {} ký trước chân {}", target.getDisplayCode(), initiator, step.stepKey());
        return signed.fileKey();
    }

    /**
     * Bước vừa giao mà chính người nhận đã ký trước trong vòng này (chân người lập) ⇒ hoàn tất luôn rồi giao bước kế; lặp
     * tới khi không còn bước nào như vậy. Trả các bước còn chờ ký thật (để báo người ký).
     */
    private List<AssignedTask> skipPresigned(ApprovalTarget target, List<AssignedTask> assigned) {
        if (presign == null || !target.isInitiatorPresign()) {
            return assigned;
        }
        List<AssignedTask> waiting = new ArrayList<>(assigned);
        // Mỗi khoá bước chỉ tự hoàn tất 1 lần: quy trình có nhánh quay lại bước cũ thì lượt sau phải ký thật.
        Set<String> skipped = new HashSet<>();
        while (!waiting.isEmpty()) {
            List<AssignedTask> done = presign.presigned(target, waiting,
                    taskFacadeService.activeTasksByBusinessKey(target.businessKey())).stream()
                    .filter(t -> skipped.add(t.taskDefKey())).toList();
            if (done.isEmpty()) {
                break;
            }
            for (AssignedTask t : done) {
                taskFacadeService.complete(t.taskId(), Map.of(VAR_APPROVED, true));
                log.info("{}: chân {} đã được {} ký trước — hoàn tất bước", target.getDisplayCode(), t.taskDefKey(),
                        t.assignee());
            }
            waiting.removeAll(done);
            waiting.addAll(taskAssigner.assignOpen(target));
        }
        return waiting;
    }

    /**
     * Chỉ người lập hồ sơ ({@code owner} = người tạo) được ký trước chân chưa tới lượt — không lấy {@code initiator} thay
     * khi thiếu {@code owner}: lúc Phê duyệt/ký SIM bên gọi điền {@code initiator} = người đang thao tác.
     */
    private static boolean isOwner(ApprovalTarget target, String username) {
        return username != null && target.getOwner() != null && username.equalsIgnoreCase(target.getOwner());
    }

    private String signAndComplete(ApprovalTarget target, String taskId, String stepKey, String stepName,
                                   String username, String remoteCertType) {
        SignedStep signed = sign(target, stepKey, stepName, username, remoteCertType);
        completeStep(target, taskId, signed.row(), username);
        return signed.fileKey();
    }

    /** Kết quả ký một chân: file mới (hoặc file cũ khi hồ sơ không ký lên file) + dòng {@code DOC_SIGNATURE} chưa ghi. */
    private record SignedStep(String fileKey, SignatureRow row) {
    }

    private SignedStep sign(ApprovalTarget target, String stepKey, String stepName, String username,
                            String remoteCertType) {
        String fileKey = target.getFileKey();
        SignatureRow.SignatureRowBuilder row = signerRow(username).signRole(stepKey)
                .signResult(SignatureRow.RESULT_SIGNED).signMode(target.getSignMode());
        if (fileKey != null) {
            SignResult r = signerRegistry.sign(target.getSignMode(), SignRequest.builder()
                    .objectKey(fileKey)
                    .ownerTable(target.getOwnerTable())
                    .ownerId(target.getOwnerId())
                    .displayCode(target.getDisplayCode())
                    .signRole(stepKey)
                    .signOrder(signatureStore.count(target.getOwnerTable(), target.getOwnerId()) + 1)
                    .anchorText(stepName)
                    .username(username)
                    .signerName(displayName(username))
                    .position(position(username))
                    .build());
            if (r == null || r.getObjectKey() == null || r.getObjectKey().isBlank()) {
                throw error("approval.sign.noFile", stepName);
            }
            fileKey = r.getObjectKey();
            row.hashAlgorithm(r.getHashAlgorithm()).signedHash(r.getSignedHash())
                    .signatureValue(r.getSignatureValue())
                    .certType(remoteCertType) // do đường ký máy chủ chọn, không tin giá trị bên ký trả về
                    .certificateNo(r.getCertificateNo());
        }
        return new SignedStep(fileKey, row.build());
    }

    /** Ghi dòng ký rồi kết thúc bước Flowable với {@code approved=true} — đoạn cuối chung của mọi đường ký. */
    private void completeStep(ApprovalTarget target, String taskId, SignatureRow row, String username) {
        signatureStore.saveSignature(target.getOwnerTable(), target.getOwnerId(), row, username);
        taskFacadeService.complete(taskId, Map.of(VAR_APPROVED, true));
    }

    private ApprovalOutcome finish(ApprovalTarget target, String fileKey, String processInstanceId,
                                   List<AssignedTask> assigned, String sender) {
        if (taskFacadeService.activeTasksByBusinessKey(target.businessKey()).isEmpty()) {
            log.info("{} đã ký đủ các bước", target.getDisplayCode());
            return new ApprovalOutcome(State.APPROVED, fileKey, processInstanceId, List.of());
        }
        assigned.forEach(t -> notifier.signRequested(target, t, sender));
        return new ApprovalOutcome(State.PENDING, fileKey, processInstanceId, assigned);
    }

    private SignatureRow.SignatureRowBuilder signerRow(String username) {
        return SignatureRow.builder().signSide(SignatureRow.SIDE_INTERNAL)
                .signerName(displayName(username)).position(position(username));
    }

    private String displayName(String username) {
        SignerDirectory d = signerDirectory.getIfAvailable();
        String name = d == null ? null : d.displayName(username);
        return name == null || name.isBlank() ? username : name;
    }

    private String position(String username) {
        SignerDirectory d = signerDirectory.getIfAvailable();
        return d == null ? null : d.position(username);
    }

    private ValidationException error(String code, Object... args) {
        return new ValidationException(messageHelper.getMessage(code, args));
    }
}
