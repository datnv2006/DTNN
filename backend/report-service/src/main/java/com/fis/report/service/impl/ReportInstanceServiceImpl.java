package com.fis.report.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.PageableUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.constants.ApprovalStatus;
import com.fis.report.dto.ApprovalStepDto;
import com.fis.report.dto.ReportInstanceDto;
import com.fis.report.entity.DocSignature;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportInstance;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.ExportFormat;
import com.fis.report.model.request.ReportInstanceFilterRequest;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportInstanceRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.ReportInstanceService;
import com.fis.report.service.approval.ReportApprovalService;
import com.fis.report.service.approval.ReportQualityFlowMemberResolver;
import com.fis.report.service.approval.ReportQualitySignerNameResolver;
import com.fis.report.service.execution.ReportExecutionService;
import com.fis.report.service.execution.ReportInstanceAttrWriter;
import com.fis.report.specification.ReportInstanceSpecification;
import com.fis.report.utils.SearchPageUtils;
import com.fis.report.utils.ReportParameterRules;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Xem {@link ReportInstanceService}. */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportInstanceServiceImpl
        extends BaseServiceImpl<ReportInstance, Long, ReportInstanceRepository>
        implements ReportInstanceService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "reportInstanceId");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm:ss");
    private static final String MSG_CONFIG_NOT_FOUND = "reportConfig.notFound";
    private static final String VIEW_SCOPE_CHECK = "scopeCheck";
    private static final String MSG_SCOPE_DENIED = "qualityReport.scope.denied";
    /** Độ dài tối đa của lý do hủy (form 500 ký tự; cột 1500 byte). */
    private static final int CANCEL_REASON_MAX_LENGTH = 500;

    private final ReportConfigRepository configRepository;
    private final ReportParameterRepository parameterRepository;
    private final ReportExecutionService executionService;
    private final ReportApprovalService approvalService;
    private final ReportInstanceAttrWriter attrWriter;
    private final ReportInstanceLifecycleService lifecycleService;
    private final ReportInstanceDuplicateGuard duplicateGuard;
    private final ReportInstanceSearchScope searchScope;
    private final MessageHelper messageHelper;
    private final ReportQualityFlowMemberResolver flowMemberResolver;
    private final ReportInstancePerformerResolver performerResolver;
    private final ReportQualitySignerNameResolver signerNameResolver;

    // ------------------------------------------------------------------ đọc

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<ReportInstanceDto> search(SearchRequest<ReportInstanceFilterRequest> request) {
        ReportInstanceFilterRequest f = request.getFilter() == null
                ? new ReportInstanceFilterRequest() : request.getFilter();
        Long configId = f.getReportConfigId();
        if (configId == null && f.getReportConfigCode() != null && !f.getReportConfigCode().isBlank()) {
            configId = configRepository.findFirstByCodeIgnoreCaseAndStatus(f.getReportConfigCode(), 1)
                    .map(ReportConfig::getReportConfigId)
                    .orElse(null);
            if (configId == null) {
                return PageableUtils.toPageableResponse(Page.empty(SearchPageUtils.toPageable(request, DEFAULT_SORT)));
            }
        }
        // Đọc tham số MỘT lần cho cả bộ lọc lẫn cờ Hủy — báo cáo không bật Hủy không phát sinh truy vấn mới.
        List<ReportParameter> definitions = configId == null ? List.of()
                : parameterRepository.findByReportConfigIdAndStatus(configId, 1);
        // R9: báo cáo bật scopeCheck — đơn vị lọc phải trong phạm vi người gọi; không chọn thì lấy đơn vị người gọi.
        Long orgId = f.getOrgId();
        if (ReportParameterRules.viewFlag(definitions, VIEW_SCOPE_CHECK)) {
            if (orgId == null) {
                orgId = ReportExecutionService.currentWarehouseId();
            } else {
                requireOrgInScope(orgId);
            }
        }
        Specification<ReportInstance> spec = ReportInstanceSpecification.hasReportConfigId(configId)
                .and(ReportInstanceSpecification.hasReportCode(f.getReportCode()))
                .and(ReportInstanceSpecification.hasIds(
                        searchScope.matchingIds(definitions, configId, orgId, f.getParams())))
                .and(ReportInstanceSpecification.hasPeriodType(f.getPeriodType()))
                .and(ReportInstanceSpecification.hasTime(f.getTime()))
                .and(ReportInstanceSpecification.hasApprovalStatus(f.getApprovalStatus()));
        Page<ReportInstance> page = repo.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        boolean anyPending = page.stream().anyMatch(e -> ApprovalStatus.PENDING.equals(e.getApprovalStatus()));
        Set<Long> signable = anyPending ? approvalService.signableInstanceIds(CoreUtils.getUsername()) : Set.of();
        Set<Long> cancellable = ReportParameterRules.viewFlag(definitions, "cancel")
                ? cancellableIds(page.getContent()) : Set.of();
        // Cột Bảng T2 chỉ tính cho báo cáo bật cờ — báo cáo khác không phát sinh truy vấn người dùng / đơn vị.
        ReportInstancePerformerResolver.Page performers = ReportParameterRules.viewFlag(definitions, "performerColumns")
                ? performerResolver.newPage() : null;
        return PageableUtils.toPageableResponse(page.map(e -> {
            ReportInstanceDto dto = withCanCancel(withCanSign(toDto(e), e, signable), e, cancellable);
            return performers == null ? dto : performerResolver.fill(dto, e, performers);
        }));
    }

    @Override
    @Transactional(readOnly = true)
    public ReportInstanceDto getDetail(Long id) {
        ReportInstance e = load(id);
        ReportInstanceDto dto = toDto(e);
        ReportConfig config = configRepository.findById(e.getReportConfigId()).orElse(null);
        if (config != null) {
            dto.setReportConfigCode(config.getCode());
            dto.setReportConfigName(config.getName());
        }
        dto.setSteps(buildSteps(e));
        Set<Long> signable = ApprovalStatus.PENDING.equals(e.getApprovalStatus())
                ? approvalService.signableInstanceIds(CoreUtils.getUsername()) : Set.of();
        return withCanCancel(withCanSign(dto, e, signable), e, cancellableIds(List.of(e)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Map<String, Object>> listColumns(Long reportConfigId) {
        List<Map<String, Object>> cols = new ArrayList<>();
        parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1)
                .stream()
                .filter(p -> p.getListColOrder() != null)
                .sorted(Comparator.comparing(ReportParameter::getListColOrder))
                .forEach(p -> cols.add(Map.of(
                        "field", p.getHiddenName(),
                        "header", (p.getListColLabel() == null || p.getListColLabel().isBlank())
                                ? p.getName() : p.getListColLabel(),
                        "order", p.getListColOrder())));
        return cols;
    }

    // ------------------------------------------------------------------ lập / sinh lại / xóa

    @Override
    public ReportInstanceDto create(Long reportConfigId, Long orgId, String orgName, Map<String, Object> params) {
        ReportConfig config = configRepository.findById(reportConfigId).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage(MSG_CONFIG_NOT_FOUND, reportConfigId)));
        List<ReportParameter> definitions = parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1);
        if (ReportParameterRules.viewOnly(definitions)) {
            throw new ValidationException("Báo cáo này chỉ xem và xuất, không lập báo cáo.");
        }
        // R9 (E-06): báo cáo bật scopeCheck chỉ lập cho đơn vị trong phạm vi người gọi.
        if (orgId != null && ReportParameterRules.viewFlag(definitions, VIEW_SCOPE_CHECK)) {
            requireOrgInScope(orgId);
        }
        boolean minimumSite = definitions.stream().anyMatch(p -> "SITE".equals(
                ReportParameterRules.of(p).path("reportView").path("minimumCreateLevel").asText()));
        if (minimumSite && orgId != null && "BUILDING".equals(repo.findWarehouseLevel(orgId))) {
            String message = ReportParameterRules.viewText(definitions, "minimumCreateMessage");
            throw new ValidationException(message != null ? message : "Kho không được phép lập báo cáo");
        }
        ReportParameterRules.validate(definitions, params, true);
        if (Integer.valueOf(1).equals(config.getCheckDuplicate())) {
            // Khóa định nghĩa báo cáo tới hết giao dịch: hai lần Lập đồng thời không cùng lọt kiểm trùng (E-07).
            // Áp dụng cho mọi báo cáo kiểm trùng (người dùng chốt 26/10/2026).
            configRepository.findByIdForUpdate(reportConfigId);
        }
        // MD chung: kiểm trùng TRƯỚC khi chạy mẫu (mẫu mới kiểm dữ liệu cấp dưới đã ký).
        duplicateGuard.check(config, orgId, orgName, params);
        String username = CoreUtils.getUsername();
        ReportInstance e = repo.save(lifecycleService.newDraft(
                reportConfigId, orgId, orgName, params, username, username));
        ReportParameterRules.applyPeriod(e, definitions, params);
        approvalService.assignCode(config, e, params);
        e.setUnsignedFileKey(exportUnsigned(config, e, params));
        return toDto(repo.save(e));
    }

    @Override
    public ReportInstanceDto regenerate(Long id) {
        ReportInstance e = load(id);
        requireDraft(e, "reportInstance.regenerate.notDraft");
        ReportConfig config = configRepository.findById(e.getReportConfigId()).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage(MSG_CONFIG_NOT_FOUND, e.getReportConfigId())));
        Map<String, Object> params = lifecycleService.readParams(e);
        approvalService.assignCode(config, e, params);
        e.setUnsignedFileKey(exportUnsigned(config, e, params));
        touch(e);
        return toDto(repo.save(e));
    }

    @Override
    public void delete(Long id) {
        ReportInstance e = load(id);
        requireDraft(e, "reportInstance.delete.notDraft");
        List<ReportParameter> definitions = parameterRepository.findByReportConfigIdAndStatus(e.getReportConfigId(), 1);
        // Báo cáo khai reportView.delete = false (BA không có Xóa): chặn cả ở backend, không chỉ ẩn nút.
        if (ReportParameterRules.viewFlagOff(definitions, "delete")) {
            throw new ValidationException(messageHelper.getMessage("reportInstance.delete.notAllowed"));
        }
        requireDeleteOwner(definitions, e);
        lifecycleService.clearSnapshot(id);
        repo.deleteById(id);
    }

    // ------------------------------------------------------------------ duyệt (uỷ quyền)

    @Override
    public ReportInstanceDto submit(Long id) {
        ReportInstance e = load(id);
        // R8 (FR-073): báo cáo bật scopeCheck chỉ cho người lập gửi duyệt bản của mình.
        if (scopeCheckEnabled(e.getReportConfigId()) && !java.util.Objects.equals(CoreUtils.getUsername(), e.getCreatedBy())) {
            throw new ValidationException(messageHelper.getMessage(MSG_SCOPE_DENIED));
        }
        ReportInstance submitted = approvalService.submit(id, lifecycleService.readParams(e));
        ReportInstanceDto dto = toDto(submitted);
        dto.setSimSignRequired(approvalService.simSignRequired(submitted, null));
        return dto;
    }

    @Override
    public ReportInstanceDto approve(Long id, String pin) {
        load(id);
        return toDto(approvalService.approve(id));
    }

    @Override
    public ReportInstanceDto reject(Long id, String reason) {
        load(id);
        return toDto(approvalService.reject(id, reason));
    }

    /**
     * Không đi qua quy trình ký: quy trình đã kết thúc khi bản được duyệt, Hủy chỉ đổi trạng thái và ghi 3 cột hủy; file
     * đã ký giữ nguyên. Khóa dòng trước khi kiểm nên hai người cùng Hủy thì người sau nhận "đã thay đổi trạng thái".
     */
    @Override
    public ReportInstanceDto cancel(Long id, String reason) {
        ReportInstance e = DataScopeContext.runUnscoped(() -> repo.findByIdForUpdate(id)).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage("reportInstance.notFound", id)));
        if (!cancelEnabled(e.getReportConfigId())) {
            throw new ValidationException(messageHelper.getMessage(MSG_SCOPE_DENIED));
        }
        requireScope(e);
        if (!ApprovalStatus.APPROVED.equals(e.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.status.changed"));
        }
        if (!cancellableIds(List.of(e)).contains(id)) {
            throw new ValidationException(messageHelper.getMessage(MSG_SCOPE_DENIED));
        }
        String text = reason == null ? "" : reason.trim();
        if (text.isEmpty()) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.cancel.reasonRequired"));
        }
        if (text.length() > CANCEL_REASON_MAX_LENGTH) {
            throw new ValidationException(messageHelper.getMessage("qualityReport.reason.tooLong",
                    CANCEL_REASON_MAX_LENGTH));
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        e.setApprovalStatus(ApprovalStatus.CANCELLED);
        e.setCancelReason(text);
        e.setCancelledBy(username);
        e.setCancelledAt(now);
        e.setUpdatedBy(username);
        e.setUpdatedAt(now);
        ReportInstance saved = repo.save(e);
        log.info("Hủy bản báo cáo {} (id {}) bởi {}", saved.getReportCode(), id, username);
        return toDto(saved);
    }

    @Override
    public void claim(Long id) {
        approvalService.claim(id);
    }

    // ------------------------------------------------------------------ file

    @Override
    @Transactional(readOnly = true)
    public byte[] file(Long id, String variant) {
        ReportInstance e = load(id);
        return lifecycleService.file(e, variant);
    }

    @Override
    @Transactional(readOnly = true)
    public ReportExecutionService.ExportResult exportSnapshot(Long id, ExportFormat format) {
        ReportInstance instance = load(id);
        ReportConfig config = configRepository.findById(instance.getReportConfigId()).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage(MSG_CONFIG_NOT_FOUND, instance.getReportConfigId())));
        if (format == ExportFormat.PDF) {
            return new ReportExecutionService.ExportResult(lifecycleService.file(instance,"current"), format.mimeType(), config.getCode()+"-"+id+".pdf");
        }
        if (format != ExportFormat.XLSX && format != ExportFormat.XLS) throw new ValidationException("Định dạng xuất không được hỗ trợ.");
        if (!Integer.valueOf(1).equals(format == ExportFormat.XLSX ? config.getExportExcel() : config.getExportXls())) {
            throw new ValidationException("Báo cáo không cho phép xuất định dạng này.");
        }
        Map<String,Object> params = lifecycleService.readParams(instance);
        if (!executionService.templateDeclares(config.getCode(),params,ReportExecutionService.INSTANCE_PARAM)) {
            throw new ValidationException("Mẫu báo cáo chưa hỗ trợ xuất dữ liệu đã lưu.");
        }
        Map<String,Object> builtIns = new HashMap<>();
        builtIns.put(ReportExecutionService.INSTANCE_PARAM,id);
        if (instance.getReportCode()!=null) builtIns.put(ReportExecutionService.REPORT_CODE_PARAM,instance.getReportCode());
        putCreatorName(config, params, instance, builtIns);
        putSignerNames(config, params, instance, builtIns);
        return executionService.export(config.getCode(),params,format,builtIns,null);
    }

    // ------------------------------------------------------------------ nội bộ

    /**
     * Xuất bản chưa ký. Chỉ gọi khi bản còn nháp — sau khi ký thì file là bằng chứng, sinh lại là
     * vô hiệu chữ ký (với {@code SIGN_MODE=HASH} thì vô hiệu toàn bộ cùng lúc).
     */
    private String exportUnsigned(ReportConfig config, ReportInstance instance, Map<String, Object> params) {
        // Query chạy MỘT lần: Jasper fill ra PDF, đồng thời từng dòng được chép vào REPORT_INSTANCE_ATTR.
        // Số liệu ghi xong TRƯỚC khi đẩy file: lỗi thì rollback mà chưa có object mồ côi trên kho file.
        Long id = instance.getReportInstanceId();
        Map<String, Object> builtIns = new HashMap<>();
        if (instance.getReportCode() != null) {
            builtIns.put(ReportExecutionService.REPORT_CODE_PARAM, instance.getReportCode());
        }
        putCreatorName(config, params, instance, builtIns);
        putSignerNames(config, params, instance, builtIns);
        var result = lifecycleService.capture(id,
                rowTap -> executionService.export(config.getCode(), params, ExportFormat.PDF, rowTap, builtIns));
        // Mẫu 2 bước (khai FIS_REPORT_INSTANCE_ID): bước 1 ở trên chỉ để chép số liệu chi tiết (ngăn/lô); file thật
        // fill lại, mẫu tổng hợp TỪ REPORT_INSTANCE_ATTR của chính bản này — số liệu bản lưu và file luôn khớp.
        if (executionService.templateDeclares(config.getCode(), params, ReportExecutionService.INSTANCE_PARAM)) {
            builtIns.put(ReportExecutionService.INSTANCE_PARAM, id);
            result = attrWriter.withConnection(conn -> executionService.export(config.getCode(), params,
                    ExportFormat.PDF, builtIns, conn));
        }
        // Lưu khoá ĐẦY ĐỦ do put() trả về — fis-file ghép base-path lúc ghi nhưng không ghép lúc đọc.
        return lifecycleService.storeUnsignedPdf(instance.getReportInstanceId(), result);
    }

    /** Mẫu khai {@code FIS_CREATOR_NAME} thì in họ tên người lập của bản (không phải người đang thao tác). */
    private void putCreatorName(ReportConfig config, Map<String, Object> params, ReportInstance instance,
                                Map<String, Object> builtIns) {
        if (executionService.templateDeclares(config.getCode(), params, ReportExecutionService.CREATOR_NAME_PARAM)) {
            builtIns.put(ReportExecutionService.CREATOR_NAME_PARAM, fullNameOf(instance.getCreatedBy()));
        }
    }

    /**
     * Mẫu khai {@code FIS_HEAD_NAME} / {@code FIS_CHECKER_NAME} thì in họ tên người ký theo luồng ký của nút kho lập bản
     * — có ngay từ lúc Lập, trước khi ký; mẫu không khai thì không tra luồng ký.
     */
    private void putSignerNames(ReportConfig config, Map<String, Object> params, ReportInstance instance,
                                Map<String, Object> builtIns) {
        if (!executionService.templateDeclares(config.getCode(), params, ReportExecutionService.HEAD_NAME_PARAM)
                && !executionService.templateDeclares(config.getCode(), params, ReportExecutionService.CHECKER_NAME_PARAM)) {
            return;
        }
        Long orgId = instance.getOrgId();
        String level = orgId == null ? null : DataScopeContext.runUnscoped(() -> repo.findWarehouseLevel(orgId));
        var names = signerNameResolver.resolveWarehouse(config, orgId, level, instance.getReportInstanceId());
        builtIns.put(ReportExecutionService.HEAD_NAME_PARAM, names.head());
        builtIns.put(ReportExecutionService.CHECKER_NAME_PARAM, names.checker());
    }

    /** Họ tên của tài khoản; chưa có hồ sơ thì giữ tên đăng nhập. */
    private String fullNameOf(String username) {
        if (username == null || username.isBlank()) {
            return "";
        }
        String fullName = DataScopeContext.runUnscoped(() -> repo.findUserFullName(username));
        return fullName == null || fullName.isBlank() ? username : fullName;
    }

    private static ReportInstanceDto withCanCancel(ReportInstanceDto dto, ReportInstance e, Set<Long> cancellable) {
        dto.setCanCancel(cancellable.contains(e.getReportInstanceId()));
        return dto;
    }

    /** Báo cáo có bật Hủy bản Đã duyệt ({@code reportView.cancel}) không. */
    private boolean cancelEnabled(Long reportConfigId) {
        return ReportParameterRules.viewFlag(parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1),
                "cancel");
    }

    /**
     * Id các bản người gọi được Hủy: bản Đã duyệt của báo cáo bật Hủy, đơn vị lập là con trực tiếp của đơn vị người gọi
     * (claim {@code warehouseId}) trong cây kho, và người gọi có vai ký trong luồng duyệt của đơn vị mình. Luồng duyệt
     * tra một lần cho mỗi báo cáo, để danh sách không gọi bpm theo từng dòng.
     */
    private Set<Long> cancellableIds(Collection<ReportInstance> rows) {
        String username = CoreUtils.getUsername();
        Long callerWarehouseId = ReportExecutionService.currentWarehouseId();
        if (username == null || callerWarehouseId == null) {
            return Set.of();
        }
        // Thứ tự kiểm từ rẻ tới đắt: cờ Hủy của báo cáo TRƯỚC — báo cáo không bật Hủy bỏ qua hẳn, không tra đơn vị cha
        // hay luồng duyệt; rồi mới tới đơn vị cha trực tiếp, sau cùng là vai ký (gọi bpm).
        Map<Long, Boolean> enabledByConfig = new HashMap<>();
        Map<Long, Long> parentOf = new HashMap<>();
        Map<Long, Boolean> approverByConfig = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (ReportInstance e : rows) {
            if (!ApprovalStatus.APPROVED.equals(e.getApprovalStatus()) || e.getOrgId() == null
                    || !Boolean.TRUE.equals(enabledByConfig.computeIfAbsent(e.getReportConfigId(), this::cancelEnabled))
                    || !callerWarehouseId.equals(parentOf.computeIfAbsent(e.getOrgId(), repo::findWarehouseParentId))) {
                continue;
            }
            boolean approver = approverByConfig.computeIfAbsent(e.getReportConfigId(), configId ->
                    configRepository.findById(configId)
                            .map(config -> flowMemberResolver.isWarehouseApprover(config, callerWarehouseId,
                                    repo.findWarehouseLevel(callerWarehouseId), username))
                            .orElse(false));
            if (approver) {
                ids.add(e.getReportInstanceId());
            }
        }
        return ids;
    }

    private static ReportInstanceDto withCanSign(ReportInstanceDto dto, ReportInstance e, Set<Long> signable) {
        dto.setCanSign(ApprovalStatus.PENDING.equals(e.getApprovalStatus())
                && signable.contains(e.getReportInstanceId()));
        return dto;
    }

    /** Chuỗi bước ký: đã ký lấy từ {@code DOC_SIGNATURE}, đang chờ lấy từ task đang mở. */
    private List<ApprovalStepDto> buildSteps(ReportInstance e) {
        List<ApprovalStepDto> steps = new ArrayList<>();
        for (DocSignature s : approvalService.signatures(e.getReportInstanceId())) {
            steps.add(ApprovalStepDto.builder()
                    .signOrder(s.getSignOrder())
                    .taskDefKey(s.getSignRole())
                    .signRole(s.getSignRole())
                    // Từ chối cũng ghi 1 dòng ký (fis-approval) — SIGN_RESULT=REJECTED, kèm lý do.
                    .state("REJECTED".equals(s.getSignResult()) ? "REJECTED" : "SIGNED")
                    .signerName(s.getSignerName())
                    .signedAt(s.getSignedAt() == null ? null : s.getSignedAt().format(DATE_TIME))
                    .build());
        }
        return steps;
    }

    private ReportInstanceDto toDto(ReportInstance e) {
        return ReportInstanceDto.builder()
                .reportInstanceId(e.getReportInstanceId())
                .reportConfigId(e.getReportConfigId())
                .reportCode(e.getReportCode())
                .codeSeq(e.getCodeSeq())
                .orgId(e.getOrgId())
                .orgName(e.getOrgName())
                .periodType(e.getPeriodType())
                .time(e.getTime())
                .approvalStatus(e.getApprovalStatus())
                .processInstanceId(e.getProcessInstanceId())
                .signMode(e.getSignMode())
                .rejectReason(e.getRejectReason())
                .cancelReason(e.getCancelReason())
                .createdUserName(e.getCreatedUserName())
                .approvedUserName(e.getApprovedUserName())
                .createdBy(e.getCreatedBy())
                .createdAt(e.getCreatedAt() == null ? null : e.getCreatedAt().format(DATE_TIME))
                .approvedAt(e.getApprovedAt() == null ? null : e.getApprovedAt().format(DATE_TIME))
                .updatedBy(e.getUpdatedBy())
                .updatedAt(e.getUpdatedAt() == null ? null : e.getUpdatedAt().format(DATE_TIME))
                .params(lifecycleService.readParams(e))
                .hasUnsignedFile(e.getUnsignedFileKey() != null && !e.getUnsignedFileKey().isBlank())
                .hasCurrentFile(e.getCurrentFileKey() != null && !e.getCurrentFileKey().isBlank())
                .build();
    }

    /** Báo cáo bật {@code reportView.deleteOwnerOnly} (spec 001 FR-063b): chỉ người lập được Xóa bản của mình. */
    private void requireDeleteOwner(List<ReportParameter> definitions, ReportInstance e) {
        if (ReportParameterRules.viewFlag(definitions, "deleteOwnerOnly")
                && !java.util.Objects.equals(CoreUtils.getUsername(), e.getCreatedBy())) {
            throw new ValidationException(messageHelper.getMessage(MSG_SCOPE_DENIED));
        }
    }

    private void requireDraft(ReportInstance e, String messageKey) {
        if (!ApprovalStatus.DRAFT.equals(e.getApprovalStatus())) {
            throw new ValidationException(messageHelper.getMessage(messageKey, e.getApprovalStatus()));
        }
    }

    /** Đọc bản báo cáo theo id; báo cáo bật {@code scopeCheck} thì kiểm luôn phạm vi đơn vị của người gọi (R9). */
    private ReportInstance load(Long id) {
        ReportInstance e = DataScopeContext.runUnscoped(() -> repo.findById(id)).orElseThrow(() ->
                new NotFoundException(messageHelper.getMessage("reportInstance.notFound", id)));
        requireScope(e);
        return e;
    }

    /** Báo cáo có bật kiểm quyền / phạm vi ({@code reportView.scopeCheck}, plan R8, R9) không. */
    private boolean scopeCheckEnabled(Long reportConfigId) {
        return ReportParameterRules.viewFlag(parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1),
                VIEW_SCOPE_CHECK);
    }

    /** R9 (E-06): bản của báo cáo bật {@code scopeCheck} phải thuộc cây con của đơn vị người gọi. */
    private void requireScope(ReportInstance e) {
        if (e.getOrgId() != null && scopeCheckEnabled(e.getReportConfigId())) {
            requireOrgInScope(e.getOrgId());
        }
    }

    /**
     * Đơn vị {@code orgId} phải là đơn vị của người gọi (claim {@code warehouseId}) hoặc nằm trong cây con của nó; ngoài
     * phạm vi thì E-06. Tài khoản không gắn kho (quản trị) không có đơn vị để so nên bỏ qua.
     */
    @Override
    public void requireOrgInScope(Long orgId) {
        Long caller = ReportExecutionService.currentWarehouseId();
        if (caller == null || caller.equals(orgId)) {
            return;
        }
        Long inSubtree = DataScopeContext.runUnscoped(() -> repo.countWarehouseInSubtree(caller, orgId));
        if (inSubtree == null || inSubtree == 0) {
            throw new ValidationException(messageHelper.getMessage(MSG_SCOPE_DENIED));
        }
    }

    private static void touch(ReportInstance e) {
        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
    }
}
