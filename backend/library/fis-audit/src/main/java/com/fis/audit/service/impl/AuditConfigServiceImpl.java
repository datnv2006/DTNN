package com.fis.audit.service.impl;

import com.fis.audit.service.AuditToggleService;
import com.fis.audit.entity.AuditConfig;
import com.fis.audit.repository.jpa.AuditConfigRepository;
import com.fis.audit.dto.AuditConfigDto;
import com.fis.audit.model.mapper.AuditConfigMapper;
import com.fis.audit.model.request.AuditConfigFilterRequest;
import com.fis.audit.service.AuditConfigService;
import com.fis.audit.specification.AuditConfigSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Cài đặt nghiệp vụ (tầng UI Admin) cho cấu hình bật/tắt audit - màn S11.
 * Tái dùng hạ tầng audit của module common: {@link AuditConfigRepository} (Oracle) và
 * {@link AuditToggleService} (nạp/đồng bộ Redis SET {@code audit:enabled}). Màn này bổ sung
 * tìm kiếm phân trang + upsert per-action + bật/tắt công tắc tổng cho giao diện quản trị.
 *
 * <p>AuditToggleService là bean có điều kiện ({@code audit.enabled=true}); dùng ObjectProvider để
 * lấy an toàn (best-effort) - khi tắt audit vẫn chỉnh cấu hình DB được, chỉ bỏ đồng bộ cache.</p>
 *
 * @author system
 * @since 2026-07-01
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class AuditConfigServiceImpl implements AuditConfigService {

    private final AuditConfigRepository auditConfigRepository;
    private final AuditConfigMapper auditConfigMapper;
    private final MessageHelper messageHelper;

    /** Schema cần liệt kê; rỗng = lấy schema của chính kết nối. */
    @Value("${audit.api.schema:}")
    private String configuredSchema;

    // Bean có điều kiện theo audit.enabled -> lấy an toàn để không bắt buộc bật audit mới chỉnh được cấu hình
    private final ObjectProvider<AuditToggleService> auditToggleServiceProvider;

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<AuditConfigDto> searchAuditConfigs(SearchRequest<AuditConfigFilterRequest> request) {
        log.info("Tìm kiếm cấu hình audit với filter: {}", request.getFilter());

        try {
            // Build điều kiện lọc động (từ khóa entityName/tableName + công tắc tổng)
            Specification<AuditConfig> specification = AuditConfigSpecification.build(request.getFilter());

            // Xác định page/size (page nhận từ FE là 1-based) - chuẩn hóa như S02
            int page = 0;
            int size = 10;
            if (request.getPagination() != null) {
                page = request.getPagination().getPage() - 1;
                if (page < 0) {
                    page = 0;
                }
                size = request.getPagination().getSize();
            }

            // Mặc định sắp theo entityName tăng dần; tôn trọng sorts nếu FE gửi
            Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "entityName"));
            if (!CollectionUtils.isEmpty(request.getSorts())) {
                Sort sort = JpaOrderUtils.buildSort(request.getSorts());
                pageable = PageRequest.of(page, size, sort);
            }

            Page<AuditConfig> configs = auditConfigRepository.findAll(specification, pageable);
            List<AuditConfigDto> dtos = auditConfigMapper.toAuditConfigDtos(configs.getContent());

            log.info("Tìm kiếm cấu hình audit thành công - tổng: {}", configs.getTotalElements());

            return PageableResponse.<AuditConfigDto>builder()
                    .content(dtos)
                    .pageNumber(configs.getNumber())
                    .pageSize(configs.getSize())
                    .totalPages(configs.getTotalPages())
                    .totalElements(configs.getTotalElements())
                    .numberOfElements(configs.getNumberOfElements())
                    .build();

        } catch (Exception e) {
            log.error("Lỗi khi tìm kiếm cấu hình audit: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public AuditConfigDto saveAuditConfig(AuditConfigDto dto) {
        log.info("Bắt đầu lưu cấu hình audit cho entity: {}", dto == null ? null : dto.getEntityName());

        try {
            validateAuditConfig(dto);
            normalizeFlags(dto);

            // Upsert theo entityName: đã có -> cập nhật; chưa có -> tạo mới
            AuditConfig existing = auditConfigRepository.findByEntityName(dto.getEntityName()).orElse(null);
            AuditConfig saved;
            if (existing != null) {
                applyToEntity(dto, existing);
                existing.setUpdatedBy(CoreUtils.getUsername());
                existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                saved = auditConfigRepository.save(existing);
                log.info("Cập nhật cấu hình audit thành công: {}", saved.getEntityName());
            } else {
                AuditConfig created = auditConfigMapper.toAuditConfigEntity(dto);
                created.setId(null);
                created.setCreatedBy(CoreUtils.getUsername());
                created.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                saved = auditConfigRepository.save(created);
                log.info("Tạo mới cấu hình audit thành công: {}", saved.getEntityName());
            }

            // Nạp lại Redis SET audit:enabled theo cấu hình mới (Rule 5) - best-effort
            reloadToggleCache();
            return auditConfigMapper.toAuditConfigDto(saved);

        } catch (Exception e) {
            log.error("Lỗi khi lưu cấu hình audit: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public AuditConfigDto updateAuditConfig(Long id, AuditConfigDto dto) {
        log.info("Bắt đầu cập nhật cấu hình audit id={}", id);

        try {
            AuditConfig existing = requireById(id);

            // dto.id có thể null hoặc lệch với path variable; ép theo path để validate trùng entityName
            // so đúng bản ghi đang sửa (nếu không sẽ báo trùng với chính nó)
            dto.setId(id);
            validateAuditConfig(dto);
            normalizeFlags(dto);

            String oldEntityName = existing.getEntityName();
            existing.setEntityName(dto.getEntityName());
            applyToEntity(dto, existing);
            existing.setUpdatedBy(CoreUtils.getUsername());
            existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            AuditConfig saved = auditConfigRepository.save(existing);

            if (!oldEntityName.equals(saved.getEntityName())) {
                // đổi khóa so khớp: entity cũ mất cấu hình -> ngừng ghi vết ngay sau khi nạp lại cache
                log.warn("Cấu hình audit id={} đổi entityName {} -> {}; entity cũ sẽ NGỪNG ghi vết",
                        id, oldEntityName, saved.getEntityName());
            }

            reloadToggleCache();
            log.info("Cập nhật cấu hình audit thành công: {}", saved.getEntityName());
            return auditConfigMapper.toAuditConfigDto(saved);

        } catch (Exception e) {
            log.error("Lỗi khi cập nhật cấu hình audit id={}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public void deleteAuditConfig(Long id) {
        log.info("Bắt đầu xóa cấu hình audit id={}", id);

        try {
            AuditConfig existing = requireById(id);
            String entityName = existing.getEntityName();

            auditConfigRepository.deleteById(id);

            // Bắt buộc nạp lại: Redis vẫn còn member "<entityName>:<ACTION>" của dòng vừa xóa,
            // không nạp lại thì listener tưởng vẫn đang bật cho tới lần reload sau.
            reloadToggleCache();

            log.info("Xóa cấu hình audit thành công: {} (entity này NGỪNG ghi vết)", entityName);

        } catch (Exception e) {
            log.error("Lỗi khi xóa cấu hình audit id={}: {}", id, e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> getDatabaseTables() {
        log.info("Lấy danh sách tên bảng của schema {}", configuredSchema);

        List<String> tables = auditConfigRepository.findTableNamesBySchema(
                (configuredSchema == null || configuredSchema.isBlank())
                        ? null : configuredSchema.trim().toUpperCase());

        log.info("Lấy danh sách bảng thành công - tổng: {}", tables.size());
        return tables;
    }

    @Override
    public AuditConfigDto toggleEnabled(Long id) {
        log.info("Bắt đầu bật/tắt công tắc audit: {}", id);

        try {
            AuditConfig config = auditConfigRepository.findById(id)
                    .orElseThrow(() -> {
                        log.error("Không tìm thấy cấu hình audit với ID: {}", id);
                        return new NotFoundException(messageHelper.getMessage("auditConfig.notFound"));
                    });

            // Đảo công tắc tổng 'Y' <-> 'N'
            boolean isCurrentlyEnabled = AuditConfig.YES.equals(config.getEnabled());
            boolean newEnabled = !isCurrentlyEnabled;

            // Ưu tiên dùng AuditToggleService (ghi DB + đồng bộ Redis atomically); fallback ghi trực tiếp
            AuditToggleService toggleService = auditToggleServiceProvider.getIfAvailable();
            if (toggleService != null) {
                toggleService.toggle(config.getEntityName(), newEnabled, CoreUtils.getUsername());
            } else {
                config.setEnabled(newEnabled ? AuditConfig.YES : AuditConfig.NO);
                config.setUpdatedBy(CoreUtils.getUsername());
                config.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
                auditConfigRepository.save(config);
                log.warn("AuditToggleService chưa sẵn sàng - chỉ ghi DB, bỏ đồng bộ Redis cho {}",
                        config.getEntityName());
            }

            // Đọc lại trạng thái sau khi toggle để trả về DTO chuẩn
            AuditConfig refreshed = auditConfigRepository.findByEntityName(config.getEntityName())
                    .orElse(config);

            log.info("Bật/tắt công tắc audit thành công: {} -> {}", id, newEnabled ? "Y" : "N");
            return auditConfigMapper.toAuditConfigDto(refreshed);

        } catch (Exception e) {
            log.error("Lỗi khi bật/tắt công tắc audit: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<AuditConfigDto> getEnabledConfigs() {
        log.info("Lấy danh sách cấu hình audit đang bật");

        try {
            List<AuditConfig> configs = auditConfigRepository.findAllEnabled();
            List<AuditConfigDto> result = auditConfigMapper.toAuditConfigDtos(configs);

            log.info("Lấy danh sách cấu hình audit đang bật thành công - tổng: {}", result.size());
            return result;

        } catch (Exception e) {
            log.error("Lỗi khi lấy danh sách cấu hình audit đang bật: {}", e.getMessage(), e);
            throw e;
        }
    }

    @Override
    public void refreshEnabledCache() {
        log.info("Nạp lại Redis SET {} từ Oracle", AuditToggleService.REDIS_ENABLED_SET);
        reloadToggleCache();
    }

    @Override
    public List<AuditConfigDto> bulkUpdate(List<Long> ids, boolean enabled) {
        log.info("Bắt đầu bulk update {} bản ghi audit config - enabled={}", ids.size(), enabled);

        try {
            if (ids == null || ids.isEmpty()) {
                log.warn("Danh sách ID rỗng, bỏ qua bulk update");
                return List.of();
            }

            List<AuditConfig> configs = auditConfigRepository.findAllById(ids);
            if (configs.isEmpty()) {
                log.warn("Không tìm thấy bản ghi nào trong danh sách ID: {}", ids);
                return List.of();
            }

            String username = CoreUtils.getUsername();
            LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

            // Cập nhật từng bản ghi
            for (AuditConfig config : configs) {
                if (enabled) {
                    // Bật: enabled='Y', logInsert/Update/Delete='Y'
                    config.setEnabled(AuditConfig.YES);
                    config.setLogInsert(AuditConfig.YES);
                    config.setLogUpdate(AuditConfig.YES);
                    config.setLogDelete(AuditConfig.YES);
                } else {
                    // Tắt: chỉ enabled='N', giữ nguyên các cờ log
                    config.setEnabled(AuditConfig.NO);
                }
                config.setUpdatedBy(username);
                config.setUpdatedAt(now);
            }

            List<AuditConfig> saved = auditConfigRepository.saveAll(configs);

            // Nạp lại cache Redis sau khi bulk update
            reloadToggleCache();

            log.info("Bulk update thành công {} bản ghi audit config", saved.size());
            return auditConfigMapper.toAuditConfigDtos(saved);

        } catch (Exception e) {
            log.error("Lỗi khi bulk update audit config: {}", e.getMessage(), e);
            throw e;
        }
    }

    /** Lấy bản ghi theo id, không có thì ném {@code NotFoundException} (dùng chung cho update/delete). */
    private AuditConfig requireById(Long id) {
        return auditConfigRepository.findById(id)
                .orElseThrow(() -> {
                    log.error("Không tìm thấy cấu hình audit với ID: {}", id);
                    return new NotFoundException(messageHelper.getMessage("auditConfig.notFound"));
                });
    }

    /**
     * Nạp lại Redis SET audit:enabled qua AuditToggleService (best-effort - không chặn nghiệp vụ).
     */
    private void reloadToggleCache() {
        AuditToggleService toggleService = auditToggleServiceProvider.getIfAvailable();
        if (toggleService == null) {
            log.warn("AuditToggleService chưa sẵn sàng - bỏ qua nạp lại cache audit:enabled (fallback DB)");
            return;
        }
        try {
            toggleService.reload();
        } catch (Exception e) {
            log.warn("Không nạp lại được cache audit:enabled: {}", e.getMessage());
        }
    }

    /**
     * Gán các trường nghiệp vụ từ DTO sang entity đang tồn tại (giữ nguyên id + audit tạo).
     */
    private void applyToEntity(AuditConfigDto dto, AuditConfig entity) {
        entity.setTableName(dto.getTableName());
        entity.setEnabled(dto.getEnabled());
        entity.setLogInsert(dto.getLogInsert());
        entity.setLogUpdate(dto.getLogUpdate());
        entity.setLogDelete(dto.getLogDelete());
    }

    /**
     * Chuẩn hóa các cờ CHAR(1) về 'Y'/'N' in hoa; giá trị rỗng mặc định 'Y' (theo default DDL).
     */
    private void normalizeFlags(AuditConfigDto dto) {
        dto.setEntityName(dto.getEntityName().trim());
        if (dto.getTableName() != null) {
            dto.setTableName(dto.getTableName().trim());
        }
        dto.setEnabled(normalizeFlag(dto.getEnabled()));
        dto.setLogInsert(normalizeFlag(dto.getLogInsert()));
        dto.setLogUpdate(normalizeFlag(dto.getLogUpdate()));
        dto.setLogDelete(normalizeFlag(dto.getLogDelete()));
    }

    /**
     * Đưa một cờ về 'Y'/'N'. FE không gửi (null/rỗng) ⇒ {@code 'Y'}, khớp {@code @PrePersist} của
     * entity và {@code DEFAULT 'Y'} của DDL — ba nguồn phải nói cùng một điều.
     *
     * <p>Chỉ đúng chữ {@code 'N'} mới là tắt; giá trị lạ quy về {@code 'Y'}.</p>
     *
     * <p>⚠️ Hệ quả vận hành: thêm một bảng qua màn hình mà không tích ô bật là audit chạy NGAY cho
     * bảng đó. Với bảng nóng (DOCUMENT, PLAN) thì mọi thao tác bắt đầu bắn message lên Kafka —
     * màn hình nên hỏi lại người dùng. File seed cố tình ghi {@code 'N'} tường minh cho cả 54 dòng
     * nên mặc định này chỉ ảnh hưởng bảng thêm mới về sau.</p>
     */
    private String normalizeFlag(String flag) {
        if (ValidationUtils.isNullOrEmpty(flag)) {
            return AuditConfig.YES;
        }
        String normalized = flag.trim().toUpperCase();
        return AuditConfig.NO.equals(normalized) ? AuditConfig.NO : AuditConfig.YES;
    }

    /**
     * Validate cấu hình: entityName bắt buộc; chặn trùng entityName (uk_audit_config) khi tạo mới.
     */
    private void validateAuditConfig(AuditConfigDto dto) {
        if (dto == null || ValidationUtils.isNullOrEmpty(dto.getEntityName())) {
            log.error("entityName không được để trống khi lưu cấu hình audit");
            throw new ValidationException(messageHelper.getMessage("auditConfig.validation.entityRequired"));
        }

        // Upsert theo entityName: chỉ coi là trùng khi id gửi lên KHÁC bản ghi đang giữ entityName đó
        String entityName = dto.getEntityName().trim();
        AuditConfig existing = auditConfigRepository.findByEntityName(entityName).orElse(null);
        if (existing == null) {
            return;
        }
        boolean isSameRecord = dto.getId() == null || existing.getId().equals(dto.getId());
        if (!isSameRecord) {
            log.error("entityName đã tồn tại: {}", entityName);
            throw new ValidationException(
                    messageHelper.getMessage("auditConfig.validation.duplicateEntity", entityName));
        }
    }
}
