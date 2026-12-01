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
import com.fis.report.dto.ReportConnectionDto;
import com.fis.report.entity.ReportConnection;
import com.fis.report.model.mapper.ReportConnectionMapper;
import com.fis.report.model.request.ReportConnectionFilterRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.report.repository.ReportApiRepository;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportConnectionRepository;
import com.fis.report.service.ReportConnectionService;
import com.fis.report.service.execution.DynamicDataSourceManager;
import com.fis.report.specification.ReportConnectionSpecification;
import com.fis.report.utils.PasswordEncrypter;
import com.fis.report.utils.SearchPageUtils;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

/**
 * Nghiệp vụ kết nối CSDL nguồn của báo cáo.
 *
 * <p>Mật khẩu lưu dạng mã hóa AES-256-GCM và <b>không bao giờ</b> trả ra ngoài. Sửa mà để trống ô
 * mật khẩu = giữ nguyên giá trị cũ.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportConnectionServiceImpl
        extends BaseServiceImpl<ReportConnection, Long, ReportConnectionRepository>
        implements ReportConnectionService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "reportConnectionId");

    /** Timeout (ms) khi bấm nút "Kiểm tra kết nối" — ngắn để người dùng không phải chờ lâu. */
    private static final int TEST_CONNECT_TIMEOUT_MS = 10_000;

    private final ReportConnectionMapper mapper;
    private final PasswordEncrypter encrypter;
    private final ReportConfigRepository reportConfigRepository;
    private final ReportApiRepository reportApiRepository;
    private final DynamicDataSourceManager dataSourceManager;
    private final MessageHelper messageHelper;

    @Override
    public ReportConnectionDto create(ReportConnectionDto dto) {
        log.info("Bắt đầu tạo kết nối CSDL báo cáo: {}", dto.getCode());
        validateRequired(dto);
        String code = dto.getCode().trim();
        // runUnscoped: check trùng phải thấy CẢ bản ghi của người khác (CLAUDE.md §16b).
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCodeIgnoreCase(code)))) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.duplicate", code));
        }

        ReportConnection entity = mapper.toEntity(dto);
        entity.setReportConnectionId(null);
        entity.setCode(code);
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        entity.setPassword(ValidationUtils.isBlank(dto.getPassword()) ? null : encrypter.encrypt(dto.getPassword()));
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportConnection saved = repo.save(entity);
        log.info("Tạo kết nối CSDL báo cáo thành công: {}", saved.getCode());
        return toResponse(saved);
    }

    @Override
    public ReportConnectionDto update(ReportConnectionDto dto) {
        if (dto.getReportConnectionId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.idRequired"));
        }
        log.info("Bắt đầu cập nhật kết nối CSDL báo cáo: {}", dto.getReportConnectionId());
        ReportConnection entity = getOrThrowNotFound(dto.getReportConnectionId());
        validateRequired(dto);

        String code = dto.getCode().trim();
        boolean duplicated = DataScopeContext.runUnscoped(
                () -> repo.existsByCodeIgnoreCaseAndReportConnectionIdNot(code, dto.getReportConnectionId()));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.duplicate", code));
        }
        if (Integer.valueOf(0).equals(dto.getStatus()) && !Integer.valueOf(0).equals(entity.getStatus())) {
            validateCanDeactivate(dto.getReportConnectionId());
        }

        entity.setCode(code);
        entity.setName(dto.getName());
        entity.setUrl(dto.getUrl());
        entity.setDriver(dto.getDriver());
        entity.setUsername(dto.getUsername());
        entity.setProperties(dto.getProperties());
        entity.setDescription(dto.getDescription());
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        // Password rỗng khi update = giữ nguyên mật khẩu cũ.
        if (!ValidationUtils.isBlank(dto.getPassword())) {
            entity.setPassword(encrypter.encrypt(dto.getPassword()));
        }
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportConnectionDto result = toResponse(repo.save(entity));
        // Gỡ pool cũ SAU khi commit -> lần chạy báo cáo kế tiếp dựng lại pool với cấu hình mới.
        evictPoolAfterCommit(entity.getReportConnectionId());
        log.info("Cập nhật kết nối CSDL báo cáo thành công: {}", entity.getCode());
        return result;
    }

    @Override
    public void softDelete(Long id) {
        log.info("Bắt đầu xóa kết nối CSDL báo cáo: {}", id);
        ReportConnection entity = getOrThrowNotFound(id);
        validateCanDeactivate(id);
        entity.setStatus(0);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        evictPoolAfterCommit(id);
        log.info("Xóa kết nối CSDL báo cáo thành công: {}", id);
    }

    private void validateCanDeactivate(Long id) {
        // Đếm bản ghi đang dùng phải BỎ enforce, không thì bản ghi vô hình -> cho xóa -> mồ côi dữ liệu.
        if (DataScopeContext.runUnscoped(() -> reportConfigRepository.countByReportConnectionIdAndStatus(id, 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.inUseByReport"));
        }
        if (DataScopeContext.runUnscoped(() -> reportApiRepository.countByReportConnectionIdAndStatus(id, 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.inUseByApi"));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ReportConnectionDto getDetail(Long id) {
        return toResponse(getOrThrowNotFound(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<ReportConnectionDto> search(SearchRequest<ReportConnectionFilterRequest> request) {
        ReportConnectionFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new ReportConnectionFilterRequest();

        Specification<ReportConnection> spec = Specification.allOf(
                ReportConnectionSpecification.hasCode(filter.getCode()),
                ReportConnectionSpecification.hasName(filter.getName()),
                ReportConnectionSpecification.hasUrl(filter.getUrl()),
                ReportConnectionSpecification.hasUsername(filter.getUsername()),
                ReportConnectionSpecification.hasDriver(filter.getDriver()),
                ReportConnectionSpecification.hasStatus(filter.getStatus()));

        Page<ReportConnection> page = repo.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        return PageableUtils.toPageableResponseWithItemMapper(page, this::toResponse);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getOptions() {
        return repo.findByStatusOrderByNameAsc(1).stream()
                .map(conn -> OptionResponse.builder()
                        .id(conn.getReportConnectionId())
                        .code(conn.getCode())
                        .name(conn.getName())
                        .build())
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public void testConnect(ReportConnectionDto dto) {
        String password = dto.getPassword();
        // Sửa mà không nhập lại password -> dùng password đã lưu (giải mã).
        if (dto.getReportConnectionId() != null && ValidationUtils.isBlank(password)) {
            ReportConnection existing = getOrThrowNotFound(dto.getReportConnectionId());
            password = ValidationUtils.isBlank(existing.getPassword())
                    ? null
                    : encrypter.decrypt(existing.getPassword());
        }
        if (ValidationUtils.isBlank(dto.getUrl()) || ValidationUtils.isBlank(dto.getDriver())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.urlDriverRequired"));
        }

        log.info("Kiểm tra kết nối CSDL báo cáo: {}", dto.getUrl());
        try (HikariDataSource ds = buildDataSource(dto, password);
             Connection conn = ds.getConnection()) {
            if (conn == null || !conn.isValid(5)) {
                throw new ValidationException(messageHelper.getMessage("reportConnection.testConnect.invalid"));
            }
        } catch (ValidationException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Kiểm tra kết nối CSDL báo cáo thất bại: {}", e.getMessage());
            throw new ValidationException(
                    messageHelper.getMessage("reportConnection.testConnect.failed", rootMessage(e)));
        }
        log.info("Kiểm tra kết nối CSDL báo cáo thành công: {}", dto.getUrl());
    }

    /**
     * Nạp theo id, không thấy thì 404.
     *
     * <p>CỐ Ý không bọc {@code runUnscoped}: bản ghi người dùng không được phép thấy thì trả
     * 404 là đúng ý (CLAUDE.md §16b).</p>
     */
    private ReportConnection getOrThrowNotFound(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportConnection.notFound", id)));
    }

    private ReportConnectionDto toResponse(ReportConnection entity) {
        ReportConnectionDto dto = mapper.toDto(entity);
        dto.setPassword(null); // không bao giờ trả password ra ngoài
        return dto;
    }

    /**
     * Gỡ pool CSDL động của một kết nối SAU khi transaction commit thành công.
     *
     * <p>Gỡ trong lúc transaction đang mở thì pool dựng lại sẽ đọc phải cấu hình CŨ (bản ghi mới
     * chưa visible cho connection khác).</p>
     */
    private void evictPoolAfterCommit(Long reportConnectionId) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            dataSourceManager.evict(reportConnectionId);
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                dataSourceManager.evict(reportConnectionId);
            }
        });
    }

    private HikariDataSource buildDataSource(ReportConnectionDto dto, String password) throws ClassNotFoundException {
        Class.forName(dto.getDriver());
        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(dto.getUrl());
        cfg.setUsername(dto.getUsername());
        cfg.setPassword(password);
        cfg.setDriverClassName(dto.getDriver());
        cfg.setMaximumPoolSize(1);
        cfg.setMinimumIdle(0);
        cfg.setConnectionTimeout(TEST_CONNECT_TIMEOUT_MS);
        cfg.setInitializationFailTimeout(TEST_CONNECT_TIMEOUT_MS);
        applyProperties(cfg, dto.getProperties());
        return new HikariDataSource(cfg);
    }

    /** Áp cấu hình pool dạng nhiều dòng "key==value" (giữ nguyên quy ước bộ tham khảo). */
    private void applyProperties(HikariConfig cfg, String properties) {
        if (ValidationUtils.isBlank(properties)) {
            return;
        }
        for (String rawLine : properties.split("\\r?\\n")) {
            String line = rawLine.trim();
            int sep = line.indexOf("==");
            String key = sep < 0 ? "" : line.substring(0, sep).trim();
            String value = sep < 0 ? "" : line.substring(sep + 2).trim();
            if (!key.isEmpty() && !value.isEmpty()) {
                applyProperty(cfg, key, value, line);
            }
        }
    }

    private void applyProperty(HikariConfig cfg, String key, String value, String rawLine) {
        try {
            switch (key) {
                case "minConnectionsPerPartition" -> cfg.setMinimumIdle(Integer.parseInt(value));
                case "maxConnectionsPerPartition" -> cfg.setMaximumPoolSize(Integer.parseInt(value));
                case "idleConnectionTestPeriodInSeconds" -> cfg.setIdleTimeout(Integer.parseInt(value) * 1000L);
                case "idleMaxAgeInMinutes" -> cfg.setMaxLifetime(Integer.parseInt(value) * 60L * 1000L);
                case "connectionTestStatement" -> cfg.setConnectionTestQuery(value);
                case "connectionTimeoutInMs" -> cfg.setConnectionTimeout(Integer.parseInt(value));
                default -> { /* bỏ qua key không nhận diện */ }
            }
        } catch (NumberFormatException ex) {
            log.warn("Bỏ qua property pool không hợp lệ: {}", rawLine);
        }
    }

    private void validateRequired(ReportConnectionDto dto) {
        if (ValidationUtils.isBlank(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.code.required"));
        }
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.name.required"));
        }
        if (ValidationUtils.isBlank(dto.getUrl())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.url.required"));
        }
        if (ValidationUtils.isBlank(dto.getDriver())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.driver.required"));
        }
        if (ValidationUtils.isBlank(dto.getUsername())) {
            throw new ValidationException(messageHelper.getMessage("reportConnection.validation.username.required"));
        }
    }

    private static String rootMessage(Throwable e) {
        Throwable cursor = e;
        while (cursor.getCause() != null && cursor.getCause() != cursor) {
            cursor = cursor.getCause();
        }
        return cursor.getMessage() != null ? cursor.getMessage() : cursor.toString();
    }
}
