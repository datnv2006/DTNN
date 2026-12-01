package com.fis.audit.service.impl;

import com.fis.audit.config.properties.AuditProperties;
import com.fis.audit.dto.AuditClientAppDto;
import com.fis.audit.entity.AuditClientApp;
import com.fis.audit.model.mapper.AuditClientAppMapper;
import com.fis.audit.model.request.AuditClientAppFilterRequest;
import com.fis.audit.repository.jpa.AuditClientAppRepository;
import com.fis.audit.service.AuditClientAppRegistry;
import com.fis.audit.service.AuditClientAppService;
import com.fis.audit.specification.AuditClientAppSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Cài đặt {@link AuditClientAppService}. Mọi lần ghi đều bỏ bộ đệm {@link AuditClientAppRegistry}
 * (sau commit) để consumer cùng service thấy ngay; service khác thì bộ đệm tự nạp lại (xem javadoc registry).
 *
 * <p><b>Mã nội bộ ({@code audit.app-code}, mặc định FPT) không được ngừng/xoá</b> — ngừng là toàn bộ
 * vết của mọi service DTNN rơi vào DLQ.</p>
 *
 * @since 16/10/2026
 */
@Slf4j
@Service
@Transactional
public class AuditClientAppServiceImpl implements AuditClientAppService {

    /** Chữ HOA, số, gạch dưới; 2–50 ký tự (khớp VARCHAR2(50) của APP_CODE). */
    static final Pattern APP_CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{2,50}$");
    static final int APP_NAME_MAX = 200;
    static final int DESCRIPTION_MAX = 1000;

    private final AuditClientAppRepository repository;
    private final AuditClientAppMapper mapper;
    private final AuditClientAppRegistry registry;
    private final MessageHelper messageHelper;
    private final String internalAppCode;

    public AuditClientAppServiceImpl(AuditClientAppRepository repository,
                                     AuditClientAppMapper mapper,
                                     AuditClientAppRegistry registry,
                                     MessageHelper messageHelper,
                                     @Value("${audit.app-code:" + AuditProperties.DEFAULT_APP_CODE + "}")
                                     String internalAppCode) {
        this.repository = repository;
        this.mapper = mapper;
        this.registry = registry;
        this.messageHelper = messageHelper;
        this.internalAppCode = AuditClientAppRegistry.normalize(internalAppCode);
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<AuditClientAppDto> search(SearchRequest<AuditClientAppFilterRequest> request) {
        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(request.getPagination().getPage() - 1, 0);
            size = request.getPagination().getSize();
        }
        Sort sort = CollectionUtils.isEmpty(request.getSorts())
                ? Sort.by(Sort.Direction.ASC, "appCode")
                : JpaOrderUtils.buildSort(request.getSorts());
        Page<AuditClientApp> result = repository.findAll(
                AuditClientAppSpecification.build(request.getFilter()), PageRequest.of(page, size, sort));
        return PageableResponse.<AuditClientAppDto>builder()
                .content(mapper.toDtos(result.getContent()))
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditClientAppDto> listAll() {
        return mapper.toDtos(repository.findAllByOrderByAppCodeAsc());
    }

    @Override
    @Transactional(readOnly = true)
    public AuditClientAppDto getById(Long id) {
        return mapper.toDto(requireById(id));
    }

    @Override
    public AuditClientAppDto create(AuditClientAppDto dto) {
        if (dto == null) {
            throw invalid("auditClientApp.validation.appCodeRequired");
        }
        String appCode = validAppCode(dto.getAppCode());
        if (repository.findByAppCode(appCode).isPresent()) {
            throw invalid("auditClientApp.validation.appCodeDuplicate", appCode);
        }
        AuditClientApp app = AuditClientApp.builder()
                .appCode(appCode)
                .createdBy(CoreUtils.getUsername())
                .createdAt(now())
                .build();
        applyEditable(app, dto, AuditClientApp.STATUS_ACTIVE);
        AuditClientApp saved = repository.save(app);
        invalidateAfterCommit();
        log.info("Tạo ứng dụng ghi vết {} ({})", saved.getAppCode(), saved.getAppName());
        return mapper.toDto(saved);
    }

    @Override
    public AuditClientAppDto update(Long id, AuditClientAppDto dto) {
        AuditClientApp app = requireById(id);
        if (dto == null) {
            throw invalid("auditClientApp.validation.appNameRequired");
        }
        if (dto.getAppCode() != null && !dto.getAppCode().isBlank()
                && !AuditClientAppRegistry.normalize(dto.getAppCode()).equals(app.getAppCode())) {
            throw invalid("auditClientApp.validation.appCodeImmutable");
        }
        applyEditable(app, dto, app.getStatus() == null ? AuditClientApp.STATUS_ACTIVE : app.getStatus());
        app.setUpdatedBy(CoreUtils.getUsername());
        app.setUpdatedAt(now());
        AuditClientApp saved = repository.save(app);
        invalidateAfterCommit();
        log.info("Cập nhật ứng dụng ghi vết {} (status={})", saved.getAppCode(), saved.getStatus());
        return mapper.toDto(saved);
    }

    @Override
    public void delete(Long id) {
        AuditClientApp app = requireById(id);
        guardInternal(app.getAppCode(), AuditClientApp.STATUS_INACTIVE);
        app.setStatus(AuditClientApp.STATUS_INACTIVE);
        app.setUpdatedBy(CoreUtils.getUsername());
        app.setUpdatedAt(now());
        repository.save(app);
        invalidateAfterCommit();
        log.info("Ngừng ứng dụng ghi vết {} — bản tin mới của app sẽ vào DLQ", app.getAppCode());
    }

    /**
     * Bỏ bộ đệm của consumer SAU khi commit: bỏ trước commit thì consumer cùng JVM có thể nạp lại đúng dữ
     * liệu CŨ trong khe hở đó và giữ nó thêm 60 giây (nặng nhất với app vừa kích hoạt lại — mã INACTIVE
     * không được đường "gặp mã lạ" nạp lại ngay).
     */
    private void invalidateAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            registry.invalidate();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                registry.invalidate();
            }
        });
    }

    /** Gán tên / mô tả / trạng thái (đã kiểm) — dùng chung cho tạo và sửa. */
    private void applyEditable(AuditClientApp app, AuditClientAppDto dto, int defaultStatus) {
        String appName = dto.getAppName() == null ? "" : dto.getAppName().trim();
        if (appName.isEmpty()) {
            throw invalid("auditClientApp.validation.appNameRequired");
        }
        if (appName.length() > APP_NAME_MAX) {
            throw invalid("auditClientApp.validation.appNameTooLong", APP_NAME_MAX);
        }
        String description = dto.getDescription() == null || dto.getDescription().isBlank()
                ? null : dto.getDescription().trim();
        if (description != null && description.length() > DESCRIPTION_MAX) {
            throw invalid("auditClientApp.validation.descriptionTooLong", DESCRIPTION_MAX);
        }
        int status = dto.getStatus() == null ? defaultStatus : dto.getStatus();
        if (status != AuditClientApp.STATUS_ACTIVE && status != AuditClientApp.STATUS_INACTIVE) {
            throw invalid("auditClientApp.validation.statusInvalid");
        }
        guardInternal(app.getAppCode(), status);
        app.setAppName(appName);
        app.setDescription(description);
        app.setStatus(status);
    }

    private void guardInternal(String appCode, int status) {
        if (status == AuditClientApp.STATUS_INACTIVE && internalAppCode.equals(appCode)) {
            throw invalid("auditClientApp.validation.internalLocked", appCode);
        }
    }

    private String validAppCode(String raw) {
        String appCode = AuditClientAppRegistry.normalize(raw);
        if (appCode == null || appCode.isEmpty()) {
            throw invalid("auditClientApp.validation.appCodeRequired");
        }
        if (!APP_CODE_PATTERN.matcher(appCode).matches()) {
            throw invalid("auditClientApp.validation.appCodeInvalid");
        }
        return appCode;
    }

    private AuditClientApp requireById(Long id) {
        return repository.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("auditClientApp.notFound")));
    }

    private ValidationException invalid(String key, Object... args) {
        return new ValidationException(args.length == 0
                ? messageHelper.getMessage(key) : messageHelper.getMessage(key, args));
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }
}
