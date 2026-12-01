package com.fis.integration.service.impl;

import com.fis.cache.helper.RedisHelper;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.integration.config.properties.IntegrationProperties;
import com.fis.integration.constants.IntegrationCacheKeys;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.exception.IntegrationException;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.model.mapper.EndpointMapper;
import com.fis.integration.model.request.EndpointDto;
import com.fis.integration.repository.ItgEndpointRepository;
import com.fis.integration.service.EndpointConfigService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.ZoneId;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

/**
 * @author system
 * @since 2026-07-16
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class EndpointConfigServiceImpl extends BaseServiceImpl<ItgEndpoint, Long, ItgEndpointRepository>
        implements EndpointConfigService {

    private static final String NOT_FOUND_CODE = "NOT_FOUND";
    private static final String ENDPOINT_NOT_FOUND_MSG = "Không tìm thấy endpoint: ";

    private static final Integer ACTIVE = 1;
    private static final String DEFAULT_ENDPOINT_TYPE = "EXTERNAL_SEND";

    private final EndpointMapper endpointMapper;
    private final RedisHelper redisHelper;
    private final IntegrationProperties properties;

    // region CRUD endpoint

    @Override
    public EndpointDto create(EndpointDto dto) {
        validate(dto);
        if (repo.existsByCode(dto.getCode())) {
            throw new IntegrationException("DUPLICATE_CODE", "Mã endpoint đã tồn tại: " + dto.getCode());
        }
        ItgEndpoint entity = endpointMapper.toEntity(dto);
        entity.setId(null);
        if (entity.getActive() == null) {
            entity.setActive(ACTIVE);
        }
        if (!StringUtils.hasText(entity.getEndpointType())) {
            // Cột NOT NULL; DB có DEFAULT nhưng Hibernate chèn NULL tường minh nên DEFAULT không ăn.
            entity.setEndpointType(DEFAULT_ENDPOINT_TYPE);
        }
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        ItgEndpoint saved = repo.save(entity);
        evictCache(saved.getCode());
        return endpointMapper.toDto(saved);
    }

    @Override
    public EndpointDto update(EndpointDto dto) {
        if (dto.getId() == null) {
            throw new IntegrationException("ID_REQUIRED", "ID không được để trống khi cập nhật");
        }
        ItgEndpoint existing = repo.findById(dto.getId())
                .orElseThrow(() -> new IntegrationException(NOT_FOUND_CODE, ENDPOINT_NOT_FOUND_MSG + dto.getId()));

        existing.setName(dto.getName());
        existing.setBaseUrl(dto.getBaseUrl());
        existing.setPath(dto.getPath());
        existing.setHttpMethod(dto.getHttpMethod());
        existing.setContentType(dto.getContentType());
        existing.setHeaderTemplate(dto.getHeaderTemplate());
        existing.setRequestTemplate(dto.getRequestTemplate());
        existing.setResponseExtract(dto.getResponseExtract());
        existing.setResultCheck(dto.getResultCheck());
        existing.setAuthType(dto.getAuthType());
        existing.setAuthUsername(dto.getAuthUsername());
        existing.setApiKeyHeader(dto.getApiKeyHeader());
        if (StringUtils.hasText(dto.getCredentialEnc())) {
            existing.setCredentialEnc(dto.getCredentialEnc());
        }
        existing.setRetry(dto.getRetry());
        existing.setSigningEnabled(dto.getSigningEnabled());
        existing.setIdempotencyEnabled(dto.getIdempotencyEnabled());
        if (dto.getActive() != null) {
            existing.setActive(dto.getActive());
        }
        // Client cũ không gửi 5 trường này: bỏ trống = giữ nguyên, không xoá trắng.
        if (StringUtils.hasText(dto.getEndpointType())) {
            existing.setEndpointType(dto.getEndpointType());
        }
        if (dto.getFilePartName() != null) {
            existing.setFilePartName(dto.getFilePartName());
        }
        if (dto.getCacheTtlSec() != null) {
            existing.setCacheTtlSec(dto.getCacheTtlSec());
        }
        if (dto.getValueField() != null) {
            existing.setValueField(dto.getValueField());
        }
        if (dto.getLabelField() != null) {
            existing.setLabelField(dto.getLabelField());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());

        ItgEndpoint saved = repo.save(existing);
        evictCache(saved.getCode());
        return endpointMapper.toDto(saved);
    }

    @Override
    public void delete(Long id) {
        ItgEndpoint existing = repo.findById(id)
                .orElseThrow(() -> new IntegrationException(NOT_FOUND_CODE, ENDPOINT_NOT_FOUND_MSG + id));
        existing.setActive(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);
        evictCache(existing.getCode());
    }

    @Override
    @Transactional(readOnly = true)
    public EndpointDto getById(Long id) {
        return repo.findById(id)
                .map(endpointMapper::toDto)
                .orElseThrow(() -> new IntegrationException(NOT_FOUND_CODE, ENDPOINT_NOT_FOUND_MSG + id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<EndpointDto> list(int page, int size) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
        Page<ItgEndpoint> data = repo.findAll(pageable);
        return PageableResponse.<EndpointDto>builder()
                .content(endpointMapper.toDtos(data.getContent()))
                .pageNumber(data.getNumber())
                .totalPages(data.getTotalPages())
                .totalElements(data.getTotalElements())
                .pageSize(size)
                .numberOfElements(data.getNumberOfElements())
                .build();
    }

    // endregion

    // region Engine support

    @Override
    @Transactional(readOnly = true)
    public EndpointConfig resolve(String code) {
        String cacheKey = IntegrationCacheKeys.endpoint(properties.getCache().getKeyPrefix(), code);

        Optional<EndpointConfig> cached = safeGetCache(cacheKey);
        if (cached.isPresent()) {
            return cached.get();
        }

        ItgEndpoint entity = repo.findByCodeAndActive(code, ACTIVE)
                .orElseThrow(() -> new IntegrationException("CONFIG_NOT_FOUND",
                        "Không tìm thấy endpoint đang hoạt động: " + code));
        EndpointConfig config = endpointMapper.toConfig(entity);

        try {
            redisHelper.set(cacheKey, config, Duration.ofSeconds(properties.getCache().getEndpointTtlSeconds()));
        } catch (Exception ex) {
            log.debug("Không cache được cấu hình endpoint {}: {}", code, ex.getMessage());
        }
        return config;
    }

    @Override
    public void evictCache(String code) {
        if (!StringUtils.hasText(code)) {
            return;
        }
        try {
            redisHelper.del(IntegrationCacheKeys.endpoint(properties.getCache().getKeyPrefix(), code));
        } catch (Exception ex) {
            log.debug("Không xóa được cache endpoint {}: {}", code, ex.getMessage());
        }
    }

    // endregion

    // region Internals

    private Optional<EndpointConfig> safeGetCache(String cacheKey) {
        try {
            return redisHelper.get(cacheKey, EndpointConfig.class);
        } catch (Exception ex) {
            log.debug("Đọc cache endpoint lỗi: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    private void validate(EndpointDto dto) {
        if (!StringUtils.hasText(dto.getCode())) {
            throw new IntegrationException("VALIDATION", "code không được để trống");
        }
        if (!StringUtils.hasText(dto.getBaseUrl())) {
            throw new IntegrationException("VALIDATION", "baseUrl không được để trống");
        }
        if (!StringUtils.hasText(dto.getHttpMethod())) {
            throw new IntegrationException("VALIDATION", "httpMethod không được để trống");
        }
    }

    // endregion
}
