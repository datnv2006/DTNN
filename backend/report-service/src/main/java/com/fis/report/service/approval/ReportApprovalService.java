package com.fis.report.service.approval;

import com.fis.approval.engine.ApprovalEngine;
import com.fis.approval.model.ApprovalOutcome;
import com.fis.approval.model.ApprovalTarget;
import com.fis.approval.sign.DocumentSignerRegistry;
import com.fis.bpm.client.dto.TaskViewDto;
import com.fis.bpm.client.service.TaskFacadeService;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.entity.DocSignature;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.repository.DocSignatureRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Vòng đời duyệt của một bản báo cáo — phần riêng của báo cáo; Gửi duyệt / Phê duyệt / Từ chối chạy qua
 * {@link ApprovalEngine} (library/fis-approval, dùng chung với chứng từ nhập/xuất).
 *
 * <pre>
 * Gửi duyệt   cấp mã → ĐÓNG BĂNG file → engine: start + người lập ký luôn + giao/báo bước kế
 * Phê duyệt   engine: chỉ người được giao — ký số, CURRENT_FILE_KEY = file API ký trả về
 * Hết bước    APPROVED
 * Từ chối     engine ghi dòng ký REJECTED + lý do; bản báo cáo REJECTED — không gửi lại, lập bản mới (MD chung)
 * </pre>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportApprovalService {

    public static final String OWNER_TABLE = "REPORT_INSTANCE";
    /** Token trong {@code FLOWABLE_PROCESS_KEY} — thay bằng cấp đơn vị lập (xem {@link #processKeyOf}). */
    static final String ORG_LEVEL_TOKEN = "{orgLevel}";
    static final String NOTIFY_EVENT = "REPORT_SIGN_REQUEST";
    static final String NOTIFY_MODULE = "REPORT";
    /** Số lần tăng STT tối đa khi mã sinh ra đã có. */
    static final int MAX_CODE_ATTEMPTS = 100;

    private final ReportInstanceRepository instanceRepository;
    private final ReportConfigRepository configRepository;
    private final DocSignatureRepository signatureRepository;
    private final DocumentSignerRegistry signerRegistry;
    private final ReportCodeGenerator codeGenerator;
    private final ReportCodeContextLoader codeContextLoader;
    private final ApprovalEngine approvalEngine;
    private final TaskFacadeService taskFacadeService;
    private final MessageHelper messageHelper;

    /**
     * Khoá quy trình của bản: {@code FLOWABLE_PROCESS_KEY}, token {@code {orgLevel}} thay bằng cấp đơn vị lập
     * (chữ thường; Kho dùng quy trình của Điểm kho — MD chung 2.1: user cấp Kho lấy theo Điểm kho cha). Mỗi cấp
     * một chuỗi ký tuần tự riêng, vd báo cáo chất lượng {@code bc-cl-{orgLevel}}: Cục / Chi cục / Điểm kho.
     */
    String processKeyOf(ReportConfig config, ReportInstance instance) {
        String key = config.getFlowableProcessKey();
        if (key == null || !key.contains(ORG_LEVEL_TOKEN)) {
            return key;
        }
        String level = orgLevel(instance);
        if (level == null) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportInstance.submit.orgLevelUnknown", instance.getOrgId()));
        }
        return processKeyFor(key, level);
    }

    /** Thay {@code {orgLevel}} bằng cấp kho chữ thường; Kho (BUILDING) dùng quy trình của Điểm kho. */
    static String processKeyFor(String key, String warehouseLevel) {
        String level = "BUILDING".equals(warehouseLevel) ? "site" : warehouseLevel.toLowerCase(Locale.ROOT);
        return key.replace(ORG_LEVEL_TOKEN, level);
    }

    private String orgLevel(ReportInstance instance) {
        return instance.getOrgId() == null ? null
                : DataScopeContext.runUnscoped(() -> instanceRepository.findWarehouseLevel(instance.getOrgId()));
    }

    /**
     * Cấp mã bản báo cáo (CODE_SEQ + REPORT_CODE) nếu chưa có. Gọi lúc LẬP để ô "Số:" của file in đúng mã
     * (MD chung 2.1); bản lập trước khi có quy tắc này thì cấp lúc Gửi duyệt.
     *
     * <p>STT đếm theo đơn vị lập, nhưng đuôi mã (Mã đơn vị – Ban/Điểm kho của user) có thể TRÙNG giữa các đơn vị
     * (Kho và Điểm kho cha cùng ra {@code .../CC-HN-Điểm kho Phúc Lý}) ⇒ mã đã có thì tăng STT tới mã chưa dùng.
     * {@code REPORT_CODE} chỉ gán vào entity SAU khi kiểm: gán trước thì truy vấn kiểm làm Hibernate flush UPDATE mã
     * trùng xuống DB ⇒ ORA-00001 thay vì thông báo.</p>
     */
    public void assignCode(ReportConfig config, ReportInstance instance, Map<String, Object> params) {
        if (instance.getReportCode() != null && !instance.getReportCode().isBlank()) {
            return;
        }
        Map<String, String> context = codeContextLoader.load(config, instance, params);
        Long instanceId = instance.getReportInstanceId();
        if (ReportCodeGenerator.isMatchScope(config)) {
            // Đếm theo khuôn mã: nhiều đơn vị chung một dãy STT ⇒ khóa định nghĩa báo cáo để không cấp trùng số (R4a).
            configRepository.findByIdForUpdate(config.getReportConfigId());
        }
        int seq = codeGenerator.nextSeq(config, instance, params, context);
        String code = null;
        for (int i = 0; i < MAX_CODE_ATTEMPTS && code == null; i++, seq++) {
            instance.setCodeSeq(seq);
            String candidate = codeGenerator.render(config, instance, params, context);
            if (!Boolean.TRUE.equals(DataScopeContext.runUnscoped(
                    () -> instanceRepository.existsByReportCodeAndReportInstanceIdNot(candidate, instanceId)))) {
                code = candidate;
            }
        }
        if (code == null) {
            // Mẫu không có {NN...}: tăng STT không đổi được mã.
            throw new ValidationException(messageHelper.getMessage("reportInstance.code.duplicate",
                    codeGenerator.render(config, instance, params, context)));
        }
        instance.setReportCode(code);
    }

    /** Khoá nghiệp vụ của instance Flowable. Quy ước dùng chung: {@code <BẢNG>:<id>}. */
    public static String businessKey(Long instanceId) {
        return ApprovalTarget.businessKey(OWNER_TABLE, instanceId);
    }

    // ------------------------------------------------------------------ Gửi duyệt

    public ReportInstance submit(Long instanceId, Map<String, Object> params) {
        return submit(instanceId, params, null);
    }

    /** Reporting-unit level is supplied by the organization-based feature, not inferred from a warehouse ID. */
    public ReportInstance submit(Long instanceId, Map<String, Object> params, String reportingLevel) {
        return submit(instanceId, params, reportingLevel, null);
    }

    /**
     * @param policy hình thức ký đã chốt bởi người gọi (đọc công tắc SIM đúng 1 lần, dùng chung với bước kiểm PIN);
     *               null ⇒ engine tự đọc công tắc toàn hệ thống
     */
    public ReportInstance submit(Long instanceId, Map<String, Object> params, String reportingLevel,
                                 com.fis.approval.engine.ApprovalMethodPolicy policy) {
        ReportInstance instance = load(instanceId);
        ReportConfig config = loadConfig(instance.getReportConfigId());

        if (!ApprovalStatus.DRAFT.equals(instance.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportInstance.submit.notDraft", instance.getApprovalStatus()));
        }
        String processKey = signKey(config, instance, reportingLevel);
        if (processKey == null || processKey.isBlank()) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportInstance.submit.noProcessKey", config.getCode()));
        }
        requireUnsignedFile(instance);
        String initiator = resolveInitiator(instance);

        assignCode(config, instance, params);
        // ĐÓNG BĂNG: từ đây cấm sinh lại file. Xem ReportInstanceServiceImpl#regenerate.
        instance.setCurrentFileKey(instance.getUnsignedFileKey());
        defaultSignModeIfMissing(instance);

        Map<String, Object> vars = new HashMap<>();
        vars.put("reportInstanceId", instanceId);
        vars.put("reportConfigId", instance.getReportConfigId());
        vars.put("reportCode", instance.getReportCode());
        vars.put("orgId", instance.getOrgId());
        if (reportingLevel == null) vars.put("warehouseId", instance.getOrgId());
        vars.put("orgLevel", reportingLevel == null ? orgLevel(instance) : reportingLevel);

        ApprovalTarget approvalTarget = target(instance, config, processKey, initiator);
        ApprovalOutcome out = reportingLevel == null
                ? submitEngine(approvalTarget, vars, policy)
                : ReportOrganizationScopeContext.run(() -> submitEngine(approvalTarget, vars, policy));
        instance.setProcessInstanceId(out.processInstanceId());
        apply(instance, out, initiator);
        log.info("Gửi duyệt bản báo cáo {} — instance {} (quy trình {})",
                instance.getReportCode(), out.processInstanceId(), processKey);
        return instanceRepository.save(instance);
    }

    private void requireUnsignedFile(ReportInstance instance) {
        if (instance.getUnsignedFileKey() == null || instance.getUnsignedFileKey().isBlank()) {
            throw new ValidationException(messageHelper.getMessage("reportInstance.submit.noFile"));
        }
    }

    /**
     * Người lập biểu (signRole CREATOR) = người Gửi duyệt (hanx 08/10). Bản lập khi report-service chưa nhận diện
     * được người dùng (trước OptionalJwtFilter) không có CREATED_BY ⇒ ghi bù bằng người gửi.
     */
    private String resolveInitiator(ReportInstance instance) {
        String initiator = CoreUtils.getUsername();
        if (initiator == null || initiator.isBlank()) {
            return instance.getCreatedBy();
        }
        if (instance.getCreatedBy() == null || instance.getCreatedBy().isBlank()) {
            instance.setCreatedBy(initiator);
            instance.setCreatedUserName(initiator);
        }
        return initiator;
    }

    private void defaultSignModeIfMissing(ReportInstance instance) {
        if (instance.getSignMode() == null || instance.getSignMode().isBlank()) {
            instance.setSignMode(signerRegistry.defaultMode().name());
        }
    }

    private ApprovalOutcome submitEngine(ApprovalTarget target, Map<String, Object> vars,
                                         com.fis.approval.engine.ApprovalMethodPolicy policy) {
        return policy == null ? approvalEngine.submit(target, vars) : approvalEngine.submit(target, vars, policy);
    }

    // ------------------------------------------------------------------ Ký / Từ chối 1 bước

    public ReportInstance approve(Long instanceId) {
        return approveInternal(instanceId, null);
    }

    public ReportInstance approveForUnit(Long instanceId, String reportingLevel) {
        return approveInternal(instanceId, reportingLevel);
    }

    private ReportInstance approveInternal(Long instanceId, String reportingLevel) {
        // Không cần PIN (hanx 08/10): API ký trả file đã ký là bước đó duyệt xong.
        return approveWith(instanceId, reportingLevel, approvalEngine::approve);
    }

    /**
     * Ký SIM (ĐT §8.2): CÙNG đường {@link #approveInternal} nhưng file đã ký có sẵn ({@code signedFileKey} do
     * {@code SimSignService} ghi) — engine ghi {@code DOC_SIGNATURE} kèm {@code EXT_REF} rồi hoàn thành bước.
     */
    public ReportInstance approveSimSigned(Long instanceId, String reportingLevel, String expectedSourceRef,
                                           String signedFileKey, String extRef, String certSerial) {
        return approveWith(instanceId, reportingLevel,
                t -> approvalEngine.approveWithSignedFile(t, expectedSourceRef, signedFileKey, extRef, certSerial));
    }

    /** Sau Gửi duyệt: SIM bật và người gửi có bước ký mở trên bản này ⇒ FE mở màn Ký số SIM. */
    public boolean simSignRequired(ReportInstance instance, String reportingLevel) {
        ApprovalTarget approvalTarget = simTarget(instance, reportingLevel);
        return reportingLevel == null
                ? approvalEngine.simSignRequired(approvalTarget)
                : ReportOrganizationScopeContext.run(() -> approvalEngine.simSignRequired(approvalTarget));
    }

    /** Hồ sơ ký của bản báo cáo (file hiện hành, quy trình theo cấp đơn vị) để dò bước đang chờ của người gọi. */
    public ApprovalTarget simTarget(ReportInstance instance, String reportingLevel) {
        ReportConfig config = loadConfig(instance.getReportConfigId());
        return target(instance, config, signKey(config, instance, reportingLevel), instance.getCreatedBy());
    }

    private ReportInstance approveWith(Long instanceId, String reportingLevel,
                                       Function<ApprovalTarget, ApprovalOutcome> action) {
        ReportInstance instance = loadPending(instanceId);
        ReportConfig config = loadConfig(instance.getReportConfigId());
        ApprovalTarget approvalTarget = target(instance, config, signKey(config, instance, reportingLevel),
                instance.getCreatedBy());
        ApprovalOutcome out = reportingLevel == null
                ? action.apply(approvalTarget)
                : ReportOrganizationScopeContext.run(() -> action.apply(approvalTarget));
        apply(instance, out, CoreUtils.getUsername());
        return instanceRepository.save(instance);
    }

    private String signKey(ReportConfig config, ReportInstance instance, String reportingLevel) {
        if (reportingLevel == null) {
            return processKeyOf(config, instance);
        }
        String processKey = config.getFlowableProcessKey() == null ? "" : config.getFlowableProcessKey();
        return processKeyFor(processKey, reportingLevel);
    }

    public ReportInstance reject(Long instanceId, String reason) {
        return rejectInternal(instanceId, reason, null);
    }

    /** Từ chối bước đang giao với quy trình theo cấp đơn vị lập (báo cáo lập theo sơ đồ tổ chức), như {@link #approveForUnit}. */
    public ReportInstance rejectForUnit(Long instanceId, String reason, String reportingLevel) {
        return rejectInternal(instanceId, reason, reportingLevel);
    }

    private ReportInstance rejectInternal(Long instanceId, String reason, String reportingLevel) {
        ReportInstance instance = loadPending(instanceId);
        ReportConfig config = loadConfig(instance.getReportConfigId());
        String key = signKey(config, instance, reportingLevel);
        ApprovalTarget approvalTarget = target(instance, config, key, instance.getCreatedBy());
        ApprovalOutcome out = reportingLevel == null
                ? approvalEngine.reject(approvalTarget, reason)
                : ReportOrganizationScopeContext.run(() -> approvalEngine.reject(approvalTarget, reason));
        instance.setRejectReason(reason.trim());
        apply(instance, out, CoreUtils.getUsername());
        return instanceRepository.save(instance);
    }

    /** Id các bản báo cáo có bước đang mở giao cho {@code username} — 1 lần gọi bpm cho cả trang danh sách. */
    public Set<Long> signableInstanceIds(String username) {
        return approvalEngine.signableOwnerIds(OWNER_TABLE, username);
    }

    public void claim(Long instanceId) {
        loadPending(instanceId);
        List<TaskViewDto> tasks = taskFacadeService.activeTasksByBusinessKey(businessKey(instanceId));
        if (tasks.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("reportInstance.task.notFound", instanceId));
        }
        taskFacadeService.claim(tasks.get(0).getTaskId(), CoreUtils.getUsername());
    }

    public List<DocSignature> signatures(Long instanceId) {
        return signatureRepository.findByOwnerTableAndOwnerIdOrderBySignOrderAsc(OWNER_TABLE, instanceId);
    }

    // ------------------------------------------------------------------ nội bộ

    private ApprovalTarget target(ReportInstance instance, ReportConfig config, String processKey, String initiator) {
        return ApprovalTarget.builder()
                .ownerTable(OWNER_TABLE)
                .ownerId(instance.getReportInstanceId())
                .processKey(processKey)
                .orgId(instance.getOrgId())
                .initiator(initiator)
                .fileKey(instance.getCurrentFileKey())
                .signMode(instance.getSignMode())
                .displayCode(instance.getReportCode())
                .displayName(config.getName())
                .orgName(instance.getOrgName())
                .validateAllSteps(true)
                .notifyEvent(NOTIFY_EVENT)
                .notifyModule(NOTIFY_MODULE)
                .notifyExtra(Map.of("reportInstanceId", instance.getReportInstanceId(),
                        "reportConfigCode", config.getCode() == null ? "" : config.getCode()))
                .build();
    }

    /** Ghi kết quả engine vào bản báo cáo: file hiện hành + trạng thái (+ người/ngày duyệt khi kết thúc). */
    private void apply(ReportInstance instance, ApprovalOutcome out, String username) {
        instance.setCurrentFileKey(out.fileKey());
        switch (out.state()) {
            case PENDING -> instance.setApprovalStatus(ApprovalStatus.PENDING);
            case APPROVED -> {
                instance.setApprovalStatus(ApprovalStatus.APPROVED);
                markDone(instance, username);
            }
            case REJECTED -> {
                instance.setApprovalStatus(ApprovalStatus.REJECTED);
                markDone(instance, username);
            }
        }
        instance.setUpdatedBy(CoreUtils.getUsername());
        instance.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
    }

    private static void markDone(ReportInstance instance, String username) {
        instance.setApprovedUserName(username);
        instance.setApprovedAt(LocalDateTime.now(ZoneId.systemDefault()));
    }

    private ReportInstance loadPending(Long id) {
        ReportInstance instance = load(id);
        if (!ApprovalStatus.PENDING.equals(instance.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportInstance.approve.notPending", instance.getApprovalStatus()));
        }
        return instance;
    }

    private ReportInstance load(Long id) {
        return instanceRepository.findById(id).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage("reportInstance.notFound", id)));
    }

    private ReportConfig loadConfig(Long id) {
        return configRepository.findById(id).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage("reportConfig.notFound", id)));
    }
}
