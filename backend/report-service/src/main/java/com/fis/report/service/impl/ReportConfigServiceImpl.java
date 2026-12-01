package com.fis.report.service.impl;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.PageableUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.dto.ReportConfigDto;
import com.fis.report.dto.ReportConfigHistoryDto;
import com.fis.report.entity.ReportConfig;
import com.fis.report.entity.ReportConfigHistory;
import com.fis.report.entity.ReportParameter;
import com.fis.report.model.mapper.ReportConfigMapper;
import com.fis.report.model.request.ReportConfigFilterRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.report.repository.ReportConfigHistoryRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.ReportConfigService;
import com.fis.report.service.execution.TemplateStorageService;
import com.fis.report.specification.ReportConfigSpecification;
import com.fis.report.utils.JrxmlParameterParser;
import com.fis.report.utils.SearchPageUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Nghiệp vụ định nghĩa báo cáo.
 *
 * <p>Ba việc đi kèm mỗi lần lưu:</p>
 * <ol>
 *   <li>Ghi file {@code .jrxml} lên kho lưu trữ, DB chỉ giữ khóa object.</li>
 *   <li>Parse {@code .jrxml} để tự sinh tham số ({@code REPORT_PARAMETER}).</li>
 *   <li>Chụp snapshot bản cũ vào {@code REPORT_CONFIG_HISTORY} khi có thay đổi đáng kể.</li>
 * </ol>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportConfigServiceImpl extends BaseServiceImpl<ReportConfig, Long, ReportConfigRepository>
        implements ReportConfigService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "reportConfigId");

    /** Thư mục con trên kho lưu trữ cho template chính của báo cáo. */
    private static final String STORAGE_SCOPE_CONFIG = "config";

    private static final String ACTION_UPDATE = "UPDATE";

    private final ReportConfigMapper mapper;
    private final ReportParameterRepository parameterRepository;
    private final ReportConfigHistoryRepository historyRepository;
    private final TemplateStorageService templateStorage;
    private final MessageHelper messageHelper;

    @Override
    public ReportConfigDto create(ReportConfigDto dto) {
        log.info("Bắt đầu tạo báo cáo: {}", dto.getCode());
        validateRequired(dto);
        String code = dto.getCode().trim();
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCodeIgnoreCase(code)))) {
            throw new ValidationException(messageHelper.getMessage("reportConfig.validation.duplicate", code));
        }

        ReportConfig entity = new ReportConfig();
        entity.setCode(code);
        applyEditableFields(entity, dto);
        if (!ValidationUtils.isNullOrEmpty(dto.getDesignTemplate())) {
            entity.setTemplateObjectKey(templateStorage.save(STORAGE_SCOPE_CONFIG, null, dto.getDesignTemplate()));
        }
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportConfig saved = repo.save(entity);
        syncParametersFromTemplate(saved.getReportConfigId(), dto.getDesignTemplate());
        log.info("Tạo báo cáo thành công: {}", saved.getCode());
        return loadDetail(saved.getReportConfigId());
    }

    @Override
    public ReportConfigDto update(ReportConfigDto dto) {
        if (dto.getReportConfigId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportConfig.validation.idRequired"));
        }
        log.info("Bắt đầu cập nhật báo cáo: {}", dto.getReportConfigId());
        ReportConfig entity = getOrThrowNotFound(dto.getReportConfigId());
        validateRequired(dto);

        String code = dto.getCode().trim();
        boolean duplicated = DataScopeContext.runUnscoped(
                () -> repo.existsByCodeIgnoreCaseAndReportConfigIdNot(code, dto.getReportConfigId()));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("reportConfig.validation.duplicate", code));
        }

        boolean templateChanged = !ValidationUtils.isNullOrEmpty(dto.getDesignTemplate());
        // Chụp snapshot bản CŨ trước khi sửa (entity còn giữ object key cũ).
        ReportConfigHistory history = isChanged(entity, dto, templateChanged) ? buildHistory(entity) : null;

        entity.setCode(code);
        applyEditableFields(entity, dto);
        // Template rỗng khi cập nhật = giữ nguyên .jrxml cũ; ngược lại ghi object mới.
        if (templateChanged) {
            entity.setTemplateObjectKey(templateStorage.save(
                    STORAGE_SCOPE_CONFIG, entity.getReportConfigId(), dto.getDesignTemplate()));
        }
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportConfig saved = repo.save(entity);
        if (history != null) {
            historyRepository.save(history);
        }
        // Chỉ đồng bộ lại tham số khi template thay đổi (giữ cấu hình tham số cũ).
        if (templateChanged) {
            syncParametersFromTemplate(saved.getReportConfigId(), dto.getDesignTemplate());
        }
        log.info("Cập nhật báo cáo thành công: {}", saved.getCode());
        return loadDetail(saved.getReportConfigId());
    }

    @Override
    public void softDelete(Long id) {
        log.info("Bắt đầu xóa báo cáo: {}", id);
        ReportConfig entity = getOrThrowNotFound(id);
        entity.setStatus(0);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        log.info("Xóa báo cáo thành công: {}", id);
    }

    @Override
    @Transactional(readOnly = true)
    public ReportConfigDto getDetail(Long id) {
        return loadDetail(id);
    }

    /** Dùng chung cho getDetail và create/update (gọi nội bộ, đã nằm trong transaction của create/update). */
    private ReportConfigDto loadDetail(Long id) {
        ReportConfig entity = getOrThrowNotFound(id);
        ReportConfigDto dto = mapper.toDto(entity);
        dto.setDesignTemplate(templateStorage.read(entity.getTemplateObjectKey()));
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public String getTemplate(Long id) {
        return templateStorage.read(getOrThrowNotFound(id).getTemplateObjectKey());
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<ReportConfigDto> search(SearchRequest<ReportConfigFilterRequest> request) {
        ReportConfigFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new ReportConfigFilterRequest();

        Specification<ReportConfig> spec = Specification.allOf(
                ReportConfigSpecification.hasCode(filter.getCode()),
                ReportConfigSpecification.hasName(filter.getName()),
                ReportConfigSpecification.hasStatus(filter.getStatus()),
                ReportConfigSpecification.hasGroup(filter.getReportGroupId()),
                ReportConfigSpecification.hasConnection(filter.getReportConnectionId()));

        Page<ReportConfig> page = repo.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        return PageableUtils.toPageableResponseWithItemMapper(page, this::toSummary);
    }

    /**
     * Danh sách báo cáo cho catalog màn Xem/Xuất — ĐẦY ĐỦ báo cáo đang hiệu lực: đăng nhập là đủ quyền
     * (hanx 28/10), cùng luật với {@code GET /report-functions/menu}.
     */
    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getOptions() {
        return repo.findByStatusOrderByNameAsc(1).stream()
                .map(report -> OptionResponse.builder()
                        .id(report.getReportConfigId())
                        .code(report.getCode())
                        .name(report.getName())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportConfigHistoryDto> getHistory(Long reportConfigId) {
        return historyRepository.findByReportConfigIdOrderByIssueDatetimeDesc(reportConfigId).stream()
                .map(ReportConfigServiceImpl::toHistoryDto)
                .toList();
    }

    private ReportConfig getOrThrowNotFound(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportConfig.notFound", id)));
    }

    /** DTO cho danh sách: bỏ nội dung .jrxml để payload không phình. */
    private ReportConfigDto toSummary(ReportConfig entity) {
        ReportConfigDto dto = mapper.toDto(entity);
        dto.setDesignTemplate(null);
        return dto;
    }

    private void applyEditableFields(ReportConfig entity, ReportConfigDto dto) {
        entity.setReportGroupId(dto.getReportGroupId());
        entity.setReportConnectionId(dto.getReportConnectionId());
        entity.setName(dto.getName());
        entity.setDescription(dto.getDescription());
        entity.setExportOnline(zeroIfNull(dto.getExportOnline()));
        entity.setExportOffline(zeroIfNull(dto.getExportOffline()));
        entity.setViewExport(zeroIfNull(dto.getViewExport()));
        entity.setExportPdf(zeroIfNull(dto.getExportPdf()));
        entity.setExportExcel(zeroIfNull(dto.getExportExcel()));
        entity.setExportXls(zeroIfNull(dto.getExportXls()));
        entity.setExportDoc(zeroIfNull(dto.getExportDoc()));
        entity.setExportCsv(zeroIfNull(dto.getExportCsv()));
        entity.setScriptValidate(dto.getScriptValidate());
        entity.setLabelWidth(dto.getLabelWidth());
        entity.setApiCallable(zeroIfNull(dto.getApiCallable()));
        entity.setDataExportMode(zeroIfNull(dto.getDataExportMode()));
        // Cấu hình luồng duyệt + ký số (2026-08-24). Load-then-copy nên field mới KHÔNG tự chảy qua
        // từ DTO — thêm cột mà quên dòng ở đây thì lưu xong đọc lại vẫn null, không lỗi nào báo.
        entity.setFlowableProcessKey(dto.getFlowableProcessKey());
        entity.setCodePattern(dto.getCodePattern());
        entity.setCodeSeqScope(dto.getCodeSeqScope());
        entity.setLowestOrgLevel(dto.getLowestOrgLevel());
        entity.setCheckDuplicate(zeroIfNull(dto.getCheckDuplicate()));
    }

    /** Parse .jrxml -> thêm tham số mới (theo hiddenName), xóa mềm tham số không còn trong template. */
    private void syncParametersFromTemplate(Long reportConfigId, String xml) {
        List<ReportParameter> parsed = JrxmlParameterParser.parse(reportConfigId, xml);
        List<ReportParameter> existing = parameterRepository.findByReportConfigIdAndStatus(reportConfigId, 1);

        Set<String> existingNames = new HashSet<>();
        existing.forEach(param -> existingNames.add(param.getHiddenName()));
        Set<String> parsedNames = new HashSet<>();
        parsed.forEach(param -> parsedNames.add(param.getHiddenName()));

        String actor = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        List<ReportParameter> toInsert = parsed.stream()
                .filter(param -> !existingNames.contains(param.getHiddenName()))
                .toList();
        toInsert.forEach(param -> {
            param.setCreatedBy(actor);
            param.setCreatedAt(now);
        });

        List<ReportParameter> toDisable = existing.stream()
                .filter(param -> !parsedNames.contains(param.getHiddenName()))
                .toList();
        toDisable.forEach(param -> {
            param.setStatus(0);
            param.setUpdatedBy(actor);
            param.setUpdatedAt(now);
        });

        parameterRepository.saveAll(toInsert);
        parameterRepository.saveAll(toDisable);
    }

    /** Snapshot bản ghi cũ để lưu lịch sử. */
    private ReportConfigHistory buildHistory(ReportConfig old) {
        return ReportConfigHistory.builder()
                .reportConfigId(old.getReportConfigId())
                .reportGroupId(old.getReportGroupId())
                .reportConnectionId(old.getReportConnectionId())
                .code(old.getCode())
                .name(old.getName())
                .description(old.getDescription())
                .exportOnline(old.getExportOnline())
                .exportOffline(old.getExportOffline())
                .status(old.getStatus())
                .templateObjectKey(old.getTemplateObjectKey())
                .issueDatetime(LocalDateTime.now(ZoneId.systemDefault()))
                .userName(CoreUtils.getUsername())
                .action(ACTION_UPDATE)
                .build();
    }

    private static ReportConfigHistoryDto toHistoryDto(ReportConfigHistory entity) {
        return ReportConfigHistoryDto.builder()
                .reportConfigHistoryId(entity.getReportConfigHistoryId())
                .reportConfigId(entity.getReportConfigId())
                .reportGroupId(entity.getReportGroupId())
                .reportConnectionId(entity.getReportConnectionId())
                .code(entity.getCode())
                .name(entity.getName())
                .description(entity.getDescription())
                .exportOnline(entity.getExportOnline())
                .exportOffline(entity.getExportOffline())
                .status(entity.getStatus())
                .issueDatetime(entity.getIssueDatetime())
                .userName(entity.getUserName())
                .action(entity.getAction())
                .build();
    }

    /** Có thay đổi đáng kể để ghi nhật ký không? */
    private boolean isChanged(ReportConfig old, ReportConfigDto dto, boolean templateChanged) {
        String newCode = dto.getCode() != null ? dto.getCode().trim() : null;
        boolean statusChanged = dto.getStatus() != null && !Objects.equals(old.getStatus(), dto.getStatus());

        return !Objects.equals(old.getCode(), newCode)
                || !Objects.equals(old.getName(), dto.getName())
                || !Objects.equals(old.getReportGroupId(), dto.getReportGroupId())
                || !Objects.equals(old.getReportConnectionId(), dto.getReportConnectionId())
                || statusChanged
                || !Objects.equals(zeroIfNull(old.getExportOnline()), zeroIfNull(dto.getExportOnline()))
                || !Objects.equals(zeroIfNull(old.getExportOffline()), zeroIfNull(dto.getExportOffline()))
                || templateChanged; // có gửi template mới lên = coi như thay đổi
    }

    private void validateRequired(ReportConfigDto dto) {
        if (ValidationUtils.isBlank(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("reportConfig.validation.code.required"));
        }
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportConfig.validation.name.required"));
        }
    }

    private static int zeroIfNull(Integer value) {
        return value != null ? value : 0;
    }
}
