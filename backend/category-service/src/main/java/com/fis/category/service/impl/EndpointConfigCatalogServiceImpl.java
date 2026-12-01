package com.fis.category.service.impl;

import com.fis.category.constants.EndpointConfigConstants;
import com.fis.category.dto.EndpointConfigDto;
import com.fis.category.model.mapper.EndpointConfigMapper;
import com.fis.category.model.request.EndpointConfigFilterRequest;
import com.fis.category.model.response.EndpointSummaryRes;
import com.fis.category.model.response.EndpointUsageRes;
import com.fis.category.repository.EndpointUsageRepository;
import com.fis.category.service.EndpointConfigCatalogService;
import com.fis.category.service.EndpointCredentialCipher;
import com.fis.category.specification.EndpointConfigSpecification;
import com.fis.common.constants.ZoneIdConstants;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Danh mục Điểm kết nối — tìm kiếm, khai mới, sửa, ngừng hoạt động.
 *
 * @author system
 * @since 2026-09-23
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class EndpointConfigCatalogServiceImpl implements EndpointConfigCatalogService {

    private static final int MAX_USAGES_IN_MESSAGE = 4;

    private final ItgEndpointRepository repository;
    private final EndpointUsageRepository usageRepository;
    private final EndpointConfigMapper mapper;
    private final MessageHelper messageHelper;
    private final EndpointCredentialCipher credentialCipher;

    @Override
    @Transactional(readOnly = true)
    public EndpointConfigDto getById(Long id) {
        return toSafeDto(findOrThrow(id));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<EndpointConfigDto> search(SearchRequest<EndpointConfigFilterRequest> request) {
        EndpointConfigFilterRequest filter = request != null && request.getFilter() != null
                ? request.getFilter()
                : new EndpointConfigFilterRequest();

        Specification<ItgEndpoint> specification = EndpointConfigSpecification.hasCode(filter.getCode())
                .and(EndpointConfigSpecification.hasName(filter.getName()))
                .and(EndpointConfigSpecification.hasEndpointType(filter.getEndpointType()))
                .and(EndpointConfigSpecification.hasActive(filter.getActive()))
                .and(EndpointConfigSpecification.hasKeyword(filter.getKeyword()));

        int page = 0;
        int size = 10;
        if (request != null && request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "code"));
        if (request != null && !CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<ItgEndpoint> result = repository.findAll(specification, pageable);
        List<EndpointConfigDto> content = result.getContent().stream().map(this::toSafeDto).toList();
        fillUsedByCount(content);

        return PageableResponse.<EndpointConfigDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public EndpointConfigDto create(EndpointConfigDto dto) {
        log.info("Bắt đầu khai điểm kết nối: {}", dto.getCode());
        normalize(dto);
        validate(dto);

        // Check trùng BỎ enforce phân quyền dữ liệu: bị lọc thì không thấy mã trùng của người khác
        // -> INSERT -> vỡ UK_ITG_ENDPOINT_1 (500) thay vì báo lỗi nghiệp vụ.
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repository.existsByCode(dto.getCode())))) {
            throw new ValidationException(
                    messageHelper.getMessage("endpointConfig.validation.code.duplicate", dto.getCode()));
        }

        ItgEndpoint entity = mapper.toEntity(dto);
        entity.setId(null);
        // PM-637: không bao giờ ghi plaintext xuống CREDENTIAL_ENC.
        entity.setCredentialEnc(encryptCredential(dto.getCredentialEnc()));
        if (entity.getActive() == null) {
            entity.setActive(EndpointConfigConstants.ACTIVE);
        }
        entity.setCreatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setCreatedBy(CoreUtils.getUsername());

        ItgEndpoint saved = persist(entity);
        log.info("Khai điểm kết nối thành công: id={}, code={}", saved.getId(), saved.getCode());
        return toSafeDto(saved);
    }

    @Override
    public EndpointConfigDto update(EndpointConfigDto dto) {
        if (dto.getId() == null) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.id.required"));
        }
        log.info("Bắt đầu cập nhật điểm kết nối: id={}", dto.getId());

        ItgEndpoint existing = findOrThrow(dto.getId());
        // Hết hiệu lực = chỉ còn Xem (diem-ket-noi.md §3.2): chặn cả khi client không ẩn nút Sửa.
        if (!Integer.valueOf(EndpointConfigConstants.ACTIVE).equals(existing.getActive())) {
            throw new ValidationException(
                    messageHelper.getMessage("endpointConfig.validation.inactive.readonly", existing.getCode()));
        }
        normalize(dto);
        // MÃ KHÓA khi sửa: DOC_FIELD_KEY.SOURCE_REF và DOC_TYPE_LOOKUP.ENDPOINT_CODE trỏ vào đây
        // bằng CODE chứ không phải khóa ngoại, đổi mã là mọi chỗ đang trỏ hỏng âm thầm. BÁO LỖI
        // chứ không lặng lẽ bỏ qua: người khai phải biết mã không đổi được, đừng tưởng đã đổi.
        if (!ValidationUtils.isNullOrBlank(dto.getCode()) && !dto.getCode().equals(existing.getCode())) {
            throw new ValidationException(
                    messageHelper.getMessage("endpointConfig.validation.code.immutable", existing.getCode()));
        }
        dto.setCode(existing.getCode());
        validate(dto);

        existing.setName(dto.getName());
        existing.setEndpointType(dto.getEndpointType());
        existing.setBaseUrl(dto.getBaseUrl());
        existing.setPath(dto.getPath());
        existing.setHttpMethod(dto.getHttpMethod());
        existing.setContentType(dto.getContentType());
        existing.setFilePartName(dto.getFilePartName());
        existing.setHeaderTemplate(dto.getHeaderTemplate());
        existing.setRequestTemplate(dto.getRequestTemplate());
        existing.setResponseExtract(dto.getResponseExtract());
        existing.setResultCheck(dto.getResultCheck());
        existing.setAuthType(dto.getAuthType());
        existing.setAuthUsername(dto.getAuthUsername());
        existing.setApiKeyHeader(dto.getApiKeyHeader());
        // Không gửi bí mật lên thì GIỮ bí mật cũ — màn hình không đọc được nó để gửi lại.
        if (!ValidationUtils.isNullOrBlank(dto.getCredentialEnc())) {
            existing.setCredentialEnc(encryptCredential(dto.getCredentialEnc()));
        }
        // Đổi từ điểm bên ngoài sang NỘI BỘ: xóa luôn bí mật cũ còn nằm trong DB. Không xóa thì
        // bản ghi nội bộ vẫn mang tài khoản kỹ thuật — đúng thứ thiết kế DB cấm.
        if (EndpointConfigConstants.TYPE_INTERNAL_LOOKUP.equals(dto.getEndpointType())) {
            existing.setCredentialEnc(null);
        }
        existing.setRetry(dto.getRetry());
        existing.setSigningEnabled(dto.getSigningEnabled());
        existing.setIdempotencyEnabled(dto.getIdempotencyEnabled());
        existing.setCacheTtlSec(dto.getCacheTtlSec());
        existing.setValueField(dto.getValueField());
        existing.setLabelField(dto.getLabelField());
        if (dto.getActive() != null) {
            // Chuyển Hết hiệu lực qua form Sửa = xóa mềm: cùng luật chặn như nút Xóa.
            if (EndpointConfigConstants.INACTIVE == dto.getActive()) {
                requireNotInUse(existing.getCode());
            }
            existing.setActive(dto.getActive());
        }
        existing.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        existing.setUpdatedBy(CoreUtils.getUsername());

        ItgEndpoint updated = persist(existing);
        log.info("Cập nhật điểm kết nối thành công: id={}, code={}", updated.getId(), updated.getCode());
        return toSafeDto(updated);
    }

    @Override
    public String deactivate(Long id) {
        ItgEndpoint entity = findOrThrow(id);
        requireNotInUse(entity.getCode());
        entity.setActive(EndpointConfigConstants.INACTIVE);
        entity.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        entity.setUpdatedBy(CoreUtils.getUsername());
        repository.save(entity);
        log.info("Đã xóa mềm điểm kết nối: id={}, code={}", id, entity.getCode());
        return entity.getCode();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EndpointConfigDto> getActive(String endpointType) {
        Specification<ItgEndpoint> specification =
                EndpointConfigSpecification.hasActive(EndpointConfigConstants.ACTIVE)
                        .and(EndpointConfigSpecification.hasEndpointType(endpointType));
        return repository.findAll(specification, Sort.by(Sort.Direction.ASC, "code"))
                .stream().map(this::toSafeDto).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<EndpointUsageRes> getUsedBy(Long id) {
        String code = findOrThrow(id).getCode();
        List<EndpointUsageRes> usages = new ArrayList<>();
        usages.addAll(usageRepository.findFieldKeyUsage(code));
        usages.addAll(usageRepository.findDocTypeFieldUsage(code));
        usages.addAll(usageRepository.findDocTypeGridUsage(code));
        usages.addAll(usageRepository.findDocTypeLookupUsage(code));
        return usages;
    }

    // ----- Nội bộ --------------------------------------------------------------------------------

    /**
     * Đếm số chỗ đang trỏ vào từng điểm của TRANG hiện tại — 4 câu cho cả trang, không phải 4 câu
     * mỗi dòng.
     */
    private void fillUsedByCount(List<EndpointConfigDto> content) {
        List<String> codes = content.stream()
                .map(EndpointConfigDto::getCode)
                .filter(code -> !ValidationUtils.isNullOrBlank(code))
                .map(String::toUpperCase)
                .toList();
        if (codes.isEmpty()) {
            return;
        }

        Map<String, Long> counts = new HashMap<>();
        accumulate(counts, usageRepository.countFieldKeyUsage(codes));
        accumulate(counts, usageRepository.countDocTypeFieldUsage(codes));
        accumulate(counts, usageRepository.countDocTypeGridUsage(codes));
        accumulate(counts, usageRepository.countDocTypeLookupUsage(codes));

        for (EndpointConfigDto dto : content) {
            String code = dto.getCode() == null ? null : dto.getCode().toUpperCase();
            dto.setUsedByCount(counts.getOrDefault(code, 0L));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public EndpointSummaryRes getSummary() {
        long total = repository.count();
        long internal = repository.count(
                EndpointConfigSpecification.hasEndpointType(EndpointConfigConstants.TYPE_INTERNAL_LOOKUP));
        return EndpointSummaryRes.builder()
                .total(total)
                .internal(internal)
                .external(total - internal)
                .build();
    }

    /** Gộp kết quả {mã, số lượng} của một câu đếm vào bảng tổng. */
    private static void accumulate(Map<String, Long> counts, List<Object[]> rows) {
        for (Object[] row : rows) {
            if (row == null || row.length < 2 || row[0] == null) {
                continue;
            }
            String code = String.valueOf(row[0]);
            long value = row[1] instanceof Number number ? number.longValue() : 0L;
            counts.merge(code, value, Long::sum);
        }
    }

    /**
     * Ghi xuống DB và đẩy xuống ngay (flush) để lỗi ràng buộc nổ TRONG hàm này.
     *
     * <p>ID sinh bằng SEQUENCE nên Hibernate hoãn INSERT tới lúc commit — lúc đó lỗi Oracle bay ra
     * khỏi service, tới {@code GlobalExceptionHandler} và toast hiện nguyên câu SQL kèm tên bảng/cột.
     * Các lỗi biết trước đã được {@link #validate} chặn bằng thông báo riêng; đây là lưới cuối cho
     * lỗi không đoán trước (vd 2 người cùng khai một mã đụng UK_ITG_ENDPOINT_1): nói câu chung, còn
     * chi tiết kỹ thuật chỉ ghi log.
     */
    private ItgEndpoint persist(ItgEndpoint entity) {
        try {
            return repository.saveAndFlush(entity);
        } catch (DataAccessException ex) {
            log.error("Lưu điểm kết nối thất bại: code={}", entity.getCode(), ex);
            throw new ValidationException(messageHelper.getMessage("endpointConfig.save.failed"), ex);
        }
    }

    private ItgEndpoint findOrThrow(Long id) {
        Optional<ItgEndpoint> found = repository.findById(id);
        return found.orElseThrow(() ->
                new ValidationException(messageHelper.getMessage("endpointConfig.notFound", id)));
    }

    /**
     * Điểm còn được trỏ tới (4 nguồn như cột "Dùng ở") thì không xóa mềm được: xóa xong mọi ô chọn
     * trỏ vào nó hỏng âm thầm. Thông báo liệt kê tối đa {@value #MAX_USAGES_IN_MESSAGE} nơi (diem-ket-noi.md §5).
     */
    private void requireNotInUse(String code) {
        List<EndpointUsageRes> usages = new ArrayList<>();
        usages.addAll(usageRepository.findFieldKeyUsage(code));
        usages.addAll(usageRepository.findDocTypeFieldUsage(code));
        usages.addAll(usageRepository.findDocTypeGridUsage(code));
        usages.addAll(usageRepository.findDocTypeLookupUsage(code));
        List<String> places = usages.stream().map(this::usagePlace).distinct().toList();
        if (places.isEmpty()) {
            return;
        }
        String shown = String.join(", ", places.subList(0, Math.min(MAX_USAGES_IN_MESSAGE, places.size())));
        if (places.size() > MAX_USAGES_IN_MESSAGE) {
            shown += " …";
        }
        throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.inUse", shown));
    }

    /** "Khoá {FIELD_KEY}" khi từ điển trường trỏ vào, "Lấy dữ liệu {mã}" / "Chứng từ {mã}" khi chứng từ trỏ vào. */
    private String usagePlace(EndpointUsageRes usage) {
        String key = switch (usage.getUsageType()) {
            case "FIELD_KEY" -> "endpointConfig.usage.fieldKey";
            case "DOC_TYPE_LOOKUP" -> "endpointConfig.usage.docTypeLookup";
            default -> "endpointConfig.usage.docType";
        };
        return messageHelper.getMessage(key, usage.getRefCode());
    }

    /**
     * Mã hoá bí mật trước khi ghi (PM-637) — dạng {@code ENC(v2:...)} mà {@code SecretResolver} của
     * fis-integration giải lúc gọi bên thứ 3. Bản mã dài hơn bản rõ (salt + IV + base64), nên kiểm
     * lại giới hạn cột trên chính giá trị sẽ ghi: vượt thì báo lỗi nghiệp vụ, không để ORA-12899.
     */
    private String encryptCredential(String plain) {
        String encrypted = credentialCipher.encrypt(plain);
        requireMaxBytes(encrypted, EndpointConfigConstants.MAX_CREDENTIAL, "endpointConfig.field.credential");
        return encrypted;
    }

    /** Bí mật KHÔNG bao giờ đi ra khỏi backend — xem Javadoc {@code EndpointConfigDto#credentialEnc}. */
    private EndpointConfigDto toSafeDto(ItgEndpoint entity) {
        EndpointConfigDto dto = mapper.toDto(entity);
        dto.setCredentialEnc(null);
        return dto;
    }

    private void normalize(EndpointConfigDto dto) {
        dto.setCode(dto.getCode() == null ? null : dto.getCode().trim().toUpperCase());
        dto.setEndpointType(dto.getEndpointType() == null ? null : dto.getEndpointType().trim().toUpperCase());
        dto.setHttpMethod(dto.getHttpMethod() == null ? null : dto.getHttpMethod().trim().toUpperCase());
        dto.setAuthType(ValidationUtils.isNullOrBlank(dto.getAuthType()) ? null : dto.getAuthType().trim().toUpperCase());
        dto.setBaseUrl(dto.getBaseUrl() == null ? null : dto.getBaseUrl().trim());
    }

    private void validate(EndpointConfigDto dto) {
        if (ValidationUtils.isNullOrBlank(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.code.required"));
        }
        if (ValidationUtils.isNullOrBlank(dto.getBaseUrl())) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.baseUrl.required"));
        }
        if (ValidationUtils.isNullOrBlank(dto.getHttpMethod())
                || !EndpointConfigConstants.HTTP_METHODS.contains(dto.getHttpMethod())) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.httpMethod.invalid"));
        }
        if (ValidationUtils.isNullOrBlank(dto.getEndpointType())
                || !EndpointConfigConstants.ENDPOINT_TYPES.contains(dto.getEndpointType())) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.endpointType.invalid"));
        }
        validateColumnLimits(dto);
        validateInternalLookup(dto);
    }

    /**
     * Độ dài và khoảng giá trị theo DDL ITG_ENDPOINT — báo tiếng Việt TRƯỚC khi chạm DB. Vượt thì
     * Oracle ném ORA-12899/01461/01438/02290 và câu lỗi kèm cả câu INSERT.
     */
    private void validateColumnLimits(EndpointConfigDto dto) {
        requireMaxBytes(dto.getCode(), EndpointConfigConstants.MAX_CODE, "endpointConfig.field.code");
        requireMaxBytes(dto.getName(), EndpointConfigConstants.MAX_NAME, "endpointConfig.field.name");
        requireMaxBytes(dto.getBaseUrl(), EndpointConfigConstants.MAX_BASE_URL, "endpointConfig.field.baseUrl");
        requireMaxBytes(dto.getPath(), EndpointConfigConstants.MAX_PATH, "endpointConfig.field.path");
        requireMaxBytes(dto.getContentType(), EndpointConfigConstants.MAX_CONTENT_TYPE,
                "endpointConfig.field.contentType");
        requireMaxBytes(dto.getFilePartName(), EndpointConfigConstants.MAX_FILE_PART_NAME,
                "endpointConfig.field.filePartName");
        requireMaxBytes(dto.getAuthType(), EndpointConfigConstants.MAX_AUTH_TYPE, "endpointConfig.field.authType");
        requireMaxBytes(dto.getAuthUsername(), EndpointConfigConstants.MAX_AUTH_USERNAME,
                "endpointConfig.field.authUsername");
        requireMaxBytes(dto.getApiKeyHeader(), EndpointConfigConstants.MAX_API_KEY_HEADER,
                "endpointConfig.field.apiKeyHeader");
        requireMaxBytes(dto.getCredentialEnc(), EndpointConfigConstants.MAX_CREDENTIAL_PLAIN,
                "endpointConfig.field.credential");
        requireMaxBytes(dto.getValueField(), EndpointConfigConstants.MAX_VALUE_FIELD,
                "endpointConfig.field.valueField");
        requireMaxBytes(dto.getLabelField(), EndpointConfigConstants.MAX_LABEL_FIELD,
                "endpointConfig.field.labelField");

        if (dto.getRetry() != null && (dto.getRetry() < 0 || dto.getRetry() > EndpointConfigConstants.MAX_RETRY)) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.retry.range"));
        }
        if (dto.getCacheTtlSec() != null
                && (dto.getCacheTtlSec() < 0 || dto.getCacheTtlSec() > EndpointConfigConstants.MAX_CACHE_TTL_SEC)) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.cacheTtl.range"));
        }
        // CK_ITG_ENDPOINT_2: ACTIVE chỉ nhận 0/1 — form luôn gửi đúng, nhưng gọi thẳng API thì không.
        if (dto.getActive() != null
                && dto.getActive() != EndpointConfigConstants.ACTIVE
                && dto.getActive() != EndpointConfigConstants.INACTIVE) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.active.invalid"));
        }
    }

    /**
     * Đếm BYTE UTF-8, không đếm ký tự: cột khai {@code VARCHAR2(n)} không kèm CHAR nên Oracle tính
     * theo byte, mà chữ có dấu tiếng Việt chiếm 2–3 byte. (Giả định DB dùng AL32UTF8.)
     * Tham số truyền dạng chuỗi để MessageFormat không chèn dấu phân cách hàng nghìn ("1.000").
     */
    private void requireMaxBytes(String value, int maxBytes, String fieldLabelKey) {
        if (value != null && value.getBytes(StandardCharsets.UTF_8).length > maxBytes) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.maxLength",
                    messageHelper.getMessage(fieldLabelKey), String.valueOf(maxBytes)));
        }
    }

    /**
     * Hai luật riêng của điểm NỘI BỘ.
     *
     * <p>Khai xác thực riêng cho điểm nội bộ là mất sạch phân quyền dữ liệu mà màn hình vẫn chạy
     * bình thường: gọi bằng tài khoản kỹ thuật thì {@code DataPermissionStatementInspector} không
     * còn phiên của người dùng để chèn điều kiện, người đơn vị A nhìn thấy dữ liệu đơn vị B.
     *
     * <p>Thiếu cặp trường giá trị/nhãn thì dropdown không dựng được — lỗi chỉ lộ ra lúc người dùng
     * mở form chứ không phải lúc khai.
     */
    private void validateInternalLookup(EndpointConfigDto dto) {
        // Cặp trường dựng dropdown: thiết kế DB bắt buộc với CẢ HAI loại LOOKUP, không riêng nội bộ.
        if (EndpointConfigConstants.LOOKUP_TYPES.contains(dto.getEndpointType())
                && (ValidationUtils.isNullOrBlank(dto.getValueField())
                        || ValidationUtils.isNullOrBlank(dto.getLabelField()))) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.internal.fields"));
        }
        if (!EndpointConfigConstants.TYPE_INTERNAL_LOOKUP.equals(dto.getEndpointType())) {
            return;
        }
        // Điểm nội bộ đi theo phiên đăng nhập: khai xác thực riêng — kiểu HOẶC bí mật — là mất lọc
        // của DATA_PERMISSION_RULE / WAREHOUSE_PERMISSION mà màn hình vẫn chạy bình thường.
        if (!ValidationUtils.isNullOrBlank(dto.getAuthType())
                || !ValidationUtils.isNullOrBlank(dto.getCredentialEnc())) {
            throw new ValidationException(messageHelper.getMessage("endpointConfig.validation.internal.auth"));
        }
    }
}
