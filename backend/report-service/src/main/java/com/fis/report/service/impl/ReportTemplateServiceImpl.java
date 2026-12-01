package com.fis.report.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.report.dto.ReportTemplateDto;
import com.fis.report.entity.ReportTemplate;
import com.fis.report.model.mapper.ReportTemplateMapper;
import com.fis.report.repository.ReportTemplateRepository;
import com.fis.report.service.ReportTemplateService;
import com.fis.report.service.execution.TemplateStorageService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Nghiệp vụ template biến thể của báo cáo.
 *
 * <p>Nội dung {@code .jrxml} KHÔNG nằm trong DB — bảng chỉ giữ khóa object, file thật ở kho lưu
 * trữ ({@code fis-file}). Vì thế DTO trả về luôn xóa {@code designTemplate} ở danh sách; muốn
 * lấy nội dung thì gọi {@link #getDesignTemplate(Long)}.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportTemplateServiceImpl extends BaseServiceImpl<ReportTemplate, Long, ReportTemplateRepository>
        implements ReportTemplateService {

    /** Thư mục con trên kho lưu trữ cho template biến thể. */
    private static final String STORAGE_SCOPE_VARIANT = "variant";

    private final ReportTemplateMapper mapper;
    private final TemplateStorageService templateStorage;
    private final MessageHelper messageHelper;

    @Override
    @Transactional(readOnly = true)
    public List<ReportTemplateDto> listByReport(Long reportConfigId) {
        return repo.findByReportConfigIdAndStatusOrderByNameAsc(reportConfigId, 1).stream()
                .map(this::toSummary)
                .toList();
    }

    @Override
    public ReportTemplateDto create(ReportTemplateDto dto) {
        log.info("Bắt đầu tạo template biến thể cho báo cáo: {}", dto.getReportConfigId());
        validateRequired(dto, true);

        ReportTemplate entity = new ReportTemplate();
        entity.setReportConfigId(dto.getReportConfigId());
        entity.setName(dto.getName());
        entity.setScriptApply(dto.getScriptApply());
        entity.setTemplateObjectKey(
                templateStorage.save(STORAGE_SCOPE_VARIANT, dto.getReportConfigId(), dto.getDesignTemplate()));
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportTemplate saved = repo.save(entity);
        log.info("Tạo template biến thể thành công: {}", saved.getReportTemplateId());
        return toSummary(saved);
    }

    @Override
    public ReportTemplateDto update(ReportTemplateDto dto) {
        if (dto.getReportTemplateId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.validation.idRequired"));
        }
        log.info("Bắt đầu cập nhật template biến thể: {}", dto.getReportTemplateId());
        ReportTemplate entity = getOrThrowNotFound(dto.getReportTemplateId());
        validateRequired(dto, false);

        entity.setName(dto.getName());
        entity.setScriptApply(dto.getScriptApply());
        // Không gửi nội dung mới = giữ nguyên file .jrxml đang có.
        if (!ValidationUtils.isNullOrEmpty(dto.getDesignTemplate())) {
            entity.setTemplateObjectKey(templateStorage.save(
                    STORAGE_SCOPE_VARIANT, entity.getReportConfigId(), dto.getDesignTemplate()));
        }
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportTemplate saved = repo.save(entity);
        log.info("Cập nhật template biến thể thành công: {}", saved.getReportTemplateId());
        return toSummary(saved);
    }

    @Override
    public void softDelete(Long reportTemplateId) {
        log.info("Bắt đầu xóa template biến thể: {}", reportTemplateId);
        ReportTemplate entity = getOrThrowNotFound(reportTemplateId);
        entity.setStatus(0);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        log.info("Xóa template biến thể thành công: {}", reportTemplateId);
    }

    @Override
    @Transactional(readOnly = true)
    public String getDesignTemplate(Long reportTemplateId) {
        return templateStorage.read(getOrThrowNotFound(reportTemplateId).getTemplateObjectKey());
    }

    private ReportTemplate getOrThrowNotFound(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportTemplate.notFound", id)));
    }

    /** DTO cho danh sách: bỏ nội dung .jrxml (có thể vài trăm KB mỗi dòng). */
    private ReportTemplateDto toSummary(ReportTemplate entity) {
        ReportTemplateDto dto = mapper.toDto(entity);
        dto.setDesignTemplate(null);
        return dto;
    }

    private void validateRequired(ReportTemplateDto dto, boolean isCreate) {
        if (dto.getReportConfigId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.validation.report.required"));
        }
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.validation.name.required"));
        }
        if (ValidationUtils.isBlank(dto.getScriptApply())) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.validation.scriptApply.required"));
        }
        if (isCreate && ValidationUtils.isNullOrEmpty(dto.getDesignTemplate())) {
            throw new ValidationException(messageHelper.getMessage("reportTemplate.validation.jrxml.required"));
        }
    }
}
