package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.dto.DocFieldKeySummaryDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocType;
import com.fis.category.entity.DocTypeField;
import com.fis.category.model.mapper.DocFieldKeyMapper;
import com.fis.category.model.request.DocFieldKeyFilterRequest;
import com.fis.category.model.response.DocFieldKeyUsageRes;
import com.fis.category.repository.DocFieldKeyRepository;
import com.fis.category.repository.DocTypeFieldRepository;
import com.fis.category.repository.DocTypeRepository;
import com.fis.category.service.DocFieldKeyService;
import com.fis.category.specification.DocFieldKeySpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocFieldKeyServiceImpl
        extends BaseServiceImpl<DocFieldKey, Long, DocFieldKeyRepository>
        implements DocFieldKeyService {
    private static final String FIELD_KEY_NOT_FOUND = "docFieldKey.notFound";


    private static final Set<String> DATA_TYPES = Set.of("STRING", "NUMBER", "DATE", "BOOLEAN", "CODE");
    private static final Set<String> STORAGE_VALUES = Set.of("HEADER", "ATTR", "CONTENT", "XREF");
    private static final Set<String> SOURCE_KINDS = Set.of("AP_DOMAIN", "API", "STATIC", "SQL");
    private static final Set<String> CLICK_ACTIONS =
            Set.of("DOC_DETAIL", "PROCESS", "REF_DOC", "CATALOG", "TAB", "URL", "DOWNLOAD");
    /** REF_DOC/CATALOG/TAB/URL cần biết đích; DOC_DETAIL/PROCESS suy được đích từ chính bản ghi. */
    private static final Set<String> CLICK_ACTIONS_REQUIRE_TARGET = Set.of("REF_DOC", "CATALOG", "TAB", "URL");

    private static final String FIELD_KEY_REGEX = "[^A-Z0-9_]";

    private final MessageHelper messageHelper;
    private final DocFieldKeyMapper docFieldKeyMapper;

    /*
     * DOC_TYPE_FIELD giờ đã có entity thật (làm xong ở tính năng "Danh mục chứng từ") — dùng để
     * trả lời "khoá này đang dùng ở chứng từ nào" thay vì tạm trả rỗng như lúc màn Từ điển
     * trường mới code xong.
     */
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocTypeRepository docTypeRepository;
    private final DocFieldKeySourceValidator sourceValidator;

    // =========================================================
    // GET DETAIL
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public DocFieldKeyDto getDocFieldKeyById(Long id) {
        log.info("Bắt đầu lấy chi tiết khoá trường, id={}", id);

        DocFieldKey entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(FIELD_KEY_NOT_FOUND, id)));

        log.info("Lấy chi tiết khoá trường thành công, id={}", id);

        return toDtoWithUsage(entity);
    }

    @Override
    @Transactional(readOnly = true)
    public DocFieldKeyDto getDocFieldKeyByKey(String fieldKey) {
        log.info("Bắt đầu lấy chi tiết khoá trường, fieldKey={}", fieldKey);

        DocFieldKey entity = repo.findByFieldKey(normalizeKey(fieldKey))
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docFieldKey.notFound.byKey", fieldKey)));

        return toDtoWithUsage(entity);
    }

    // =========================================================
    // SEARCH
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DocFieldKeyDto> searchDocFieldKeys(SearchRequest<DocFieldKeyFilterRequest> request) {
        log.info("Bắt đầu tìm kiếm khoá trường");

        if (request == null) {
            request = new SearchRequest<>();
        }

        DocFieldKeyFilterRequest filter =
                request.getFilter() != null ? request.getFilter() : new DocFieldKeyFilterRequest();

        Specification<DocFieldKey> specification =
                DocFieldKeySpecification.hasKeyword(filter.getKeyword())
                        .and(DocFieldKeySpecification.hasDataType(filter.getDataType()))
                        .and(DocFieldKeySpecification.hasStatus(filter.getStatus()));

        /*
         * FE gửi page bắt đầu từ 1, Spring Data bắt đầu từ 0 (§13 CLAUDE.md).
         */
        int page = 0;
        int size = 10;

        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            if (request.getPagination().getSize() > 0) {
                size = request.getPagination().getSize();
            }
        }

        /* Mặc định sắp theo mã khoá — đúng chất "từ điển", dễ dò hơn createdAt. */
        Sort defaultSort = Sort.by(Sort.Order.asc("fieldKey"));

        Pageable pageable = PageRequest.of(page, size, defaultSort);

        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<DocFieldKey> result = repo.findAll(specification, pageable);

        List<DocFieldKeyDto> content = result.getContent()
                .stream()
                .map(docFieldKeyMapper::toDocFieldKeyDto)
                .toList();
        attachUsedCounts(content);

        log.info("Tìm kiếm khoá trường thành công, totalElements={}", result.getTotalElements());

        return PageableResponse.<DocFieldKeyDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    // =========================================================
    // CREATE
    // =========================================================

    @Override
    public DocFieldKeyDto addNewDocFieldKey(DocFieldKeyDto dto) {
        log.info("Bắt đầu tạo khoá trường, fieldKey={}", dto != null ? dto.getFieldKey() : null);

        if (dto == null) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.required"));
        }

        normalizeDto(dto);
        validateCommon(dto);

        /* Check trùng mã — bọc runUnscoped để không bị data permission che mất bản ghi của user khác (§16b). */
        boolean exists = DataScopeContext.runUnscoped(() -> repo.existsByFieldKey(dto.getFieldKey()));

        if (exists) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.fieldKey.duplicate", dto.getFieldKey()));
        }

        DocFieldKey entity = docFieldKeyMapper.toDocFieldKeyEntity(dto);

        entity.setDocFieldKeyId(null);

        if (entity.getShowInList() == null) {
            entity.setShowInList(0);
        }
        if (entity.getStatus() == null) {
            entity.setStatus(1);
        }

        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        entity.setUpdatedBy(CoreUtils.getUsername());

        DocFieldKey saved = repo.save(entity);

        log.info("Tạo khoá trường thành công, id={}, fieldKey={}", saved.getDocFieldKeyId(), saved.getFieldKey());

        return toDtoWithUsage(saved);
    }

    // =========================================================
    // UPDATE
    // =========================================================

    @Override
    public DocFieldKeyDto updateDocFieldKey(DocFieldKeyDto dto) {

        if (dto == null || dto.getDocFieldKeyId() == null) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.id.required"));
        }

        DocFieldKey existing = repo.findById(dto.getDocFieldKeyId())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(FIELD_KEY_NOT_FOUND, dto.getDocFieldKeyId())));

        requireActive(existing);

        normalizeDto(dto);
        validateCommon(dto);

        if (!existing.getFieldKey().equalsIgnoreCase(dto.getFieldKey())) {
            rejectInUse(existing, "docFieldKey.validation.rename.inUse");
            boolean exists = DataScopeContext.runUnscoped(
                    () -> repo.existsByFieldKeyAndIdNot(dto.getFieldKey(), existing.getDocFieldKeyId()));

            if (exists) {
                throw new ValidationException(
                        messageHelper.getMessage("docFieldKey.validation.fieldKey.duplicate", dto.getFieldKey()));
            }
        }

        if (Integer.valueOf(0).equals(dto.getStatus())) rejectInUse(existing, "docFieldKey.validation.delete.inUse");

        existing.setFieldKey(dto.getFieldKey());
        existing.setLabelVi(dto.getLabelVi());
        existing.setDataType(dto.getDataType());
        existing.setStorage(dto.getStorage());
        existing.setLinkType(dto.getLinkType());
        existing.setSourceKind(dto.getSourceKind());
        existing.setSourceRef(dto.getSourceRef());
        existing.setShowInList(dto.getShowInList() != null ? dto.getShowInList() : 0);
        existing.setClickAction(dto.getClickAction());
        existing.setClickTarget(dto.getClickTarget());
        existing.setDescription(dto.getDescription());
        existing.setStatus(dto.getStatus() != null ? dto.getStatus() : existing.getStatus());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());

        DocFieldKey updated = repo.save(existing);

        log.info("Cập nhật khoá trường thành công, id={}, fieldKey={}",
                updated.getDocFieldKeyId(), updated.getFieldKey());

        return toDtoWithUsage(updated);
    }

    // =========================================================
    // DELETE — xóa mềm theo tu-dien-truong.md §5
    // =========================================================

    @Override
    public void deleteDocFieldKey(Long id) {
        log.info("Bắt đầu xoá khoá trường, id={}", id);

        DocFieldKey existing = repo.findById(id)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage(FIELD_KEY_NOT_FOUND, id)));

        requireActive(existing);
        rejectInUse(existing, "docFieldKey.validation.delete.inUse");
        existing.setStatus(0);
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        existing.setUpdatedBy(CoreUtils.getUsername());
        repo.save(existing);

        log.info("Ngừng hiệu lực khoá trường, id={}, fieldKey={}", id, existing.getFieldKey());
    }

    private void requireActive(DocFieldKey key) {
        if (!Integer.valueOf(1).equals(key.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.inactive", key.getFieldKey()));
        }
    }

    private void rejectInUse(DocFieldKey existing, String messageKey) {

        /*
         * Chặn xoá khi khoá đang được dùng ở loại chứng từ nào đó (đặc tả mục 24, 69, 79) —
         * runUnscoped vì đây là query TOÀN VẸN DỮ LIỆU (§16b CLAUDE.md): không bọc thì chứng từ
         * của người khác ngoài phạm vi phân quyền dữ liệu hiện tại sẽ "vô hình", cho xoá lọt và
         * để lại DOC_TYPE_FIELD mồ côi trỏ khoá không còn tồn tại.
         */
        List<DocFieldKeyUsageRes> usage = DataScopeContext.runUnscoped(() -> buildUsage(existing.getFieldKey()));
        if (!usage.isEmpty()) {
            String codes = usage.stream()
                    .map(DocFieldKeyUsageRes::getDocTypeCode)
                    .filter(Objects::nonNull)
                    .collect(Collectors.joining(", "));
            throw new ValidationException(messageHelper.getMessage(
                    messageKey, existing.getFieldKey(), usage.size(), codes));
        }
    }

    // =========================================================
    // USED BY ("Dùng ở" — đặc tả mục VI)
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public List<DocFieldKeyUsageRes> getUsedBy(Long id) {
        DocFieldKey entity = repo.findById(id)
                .orElseThrow(() -> new ValidationException(messageHelper.getMessage(FIELD_KEY_NOT_FOUND, id)));

        /*
         * Đọc để HIỂN THỊ (popup "Dùng ở"), không phải kiểm tra toàn vẹn trước khi ghi — KHÔNG
         * bọc runUnscoped, người dùng chỉ nên thấy đúng phạm vi chứng từ họ được phép xem
         * (§16b CLAUDE.md — khác với nhánh chặn xoá ở deleteDocFieldKey()).
         */
        return buildUsage(entity.getFieldKey());
    }

    /**
     * Chứng từ nào đang dùng một khoá trường — gộp cả trường vùng đầu form lẫn cột lưới (2 vị
     * trí khác nhau trong cùng bảng DOC_TYPE_FIELD, phân biệt bằng GRID_KEY).
     */
    private List<DocFieldKeyUsageRes> buildUsage(String fieldKey) {
        List<DocTypeField> rows = docTypeFieldRepository.findByFieldKeyOrderByDocTypeIdAscGridKeyAsc(fieldKey);
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, List<DocTypeField>> byDocType = rows.stream()
                .collect(Collectors.groupingBy(DocTypeField::getDocTypeId, LinkedHashMap::new, Collectors.toList()));

        Map<Long, DocType> docTypeById = docTypeRepository.findAllByIds(byDocType.keySet()).stream()
                .collect(Collectors.toMap(DocType::getDocTypeId, dt -> dt, (a, b) -> a));

        List<DocFieldKeyUsageRes> result = new ArrayList<>(byDocType.size());
        for (Map.Entry<Long, List<DocTypeField>> e : byDocType.entrySet()) {
            DocType dt = docTypeById.get(e.getKey());
            boolean inHeader = e.getValue().stream().anyMatch(f -> f.getGridKey() == null);
            List<String> gridKeys = e.getValue().stream()
                    .map(DocTypeField::getGridKey)
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            result.add(DocFieldKeyUsageRes.builder()
                    .docTypeId(e.getKey())
                    .docTypeCode(dt != null ? dt.getCode() : null)
                    .docTypeName(dt != null ? dt.getName() : null)
                    .inHeader(inHeader)
                    .gridKeys(gridKeys)
                    .build());
        }
        return result;
    }

    // =========================================================
    // SUMMARY
    // =========================================================

    @Override
    @Transactional(readOnly = true)
    public DocFieldKeySummaryDto getSummary() {
        long total = DataScopeContext.runUnscoped(() -> repo.count());

        return DocFieldKeySummaryDto.builder()
                .totalCount(total)
                .build();
    }

    // =========================================================
    // VALIDATION
    // =========================================================

    private void validateCommon(DocFieldKeyDto dto) {

        if (ValidationUtils.isNullOrEmpty(dto.getFieldKey())) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.fieldKey.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getLabelVi())) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.labelVi.required"));
        }

        if (ValidationUtils.isNullOrEmpty(dto.getDataType()) || !DATA_TYPES.contains(dto.getDataType())) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.dataType.invalid", dto.getDataType()));
        }

        if (!STORAGE_VALUES.contains(dto.getStorage())) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.storage.invalid", dto.getStorage()));
        }

        /* CK_DOC_FIELD_KEY_5: STORAGE=XREF thì bắt buộc có vai liên kết. */
        if ("XREF".equals(dto.getStorage()) && ValidationUtils.isNullOrEmpty(dto.getLinkType())) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.storage.xrefRequiresLinkType"));
        }

        if (!ValidationUtils.isNullOrEmpty(dto.getSourceKind()) && !SOURCE_KINDS.contains(dto.getSourceKind())) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.sourceKind.invalid", dto.getSourceKind()));
        }

        validateClickAction(dto);
        if (dto.getStatus() != null && dto.getStatus() != 0 && dto.getStatus() != 1) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.status.invalid"));
        }
        if (isTooLong(dto)) {
            throw new ValidationException(messageHelper.getMessage("docFieldKey.validation.tooLong"));
        }
        sourceValidator.validate(dto);
    }

    private void validateClickAction(DocFieldKeyDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getClickAction())) {
            return;
        }
        if (!CLICK_ACTIONS.contains(dto.getClickAction())) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.clickAction.invalid", dto.getClickAction()));
        }
        if (CLICK_ACTIONS_REQUIRE_TARGET.contains(dto.getClickAction())
                && ValidationUtils.isNullOrEmpty(dto.getClickTarget())) {
            throw new ValidationException(
                    messageHelper.getMessage("docFieldKey.validation.clickAction.requiresTarget", dto.getClickAction()));
        }
    }

    private static boolean isTooLong(DocFieldKeyDto dto) {
        return dto.getFieldKey().length() > 60 || dto.getLabelVi().length() > 255
                || dto.getDescription() != null && dto.getDescription().length() > 1000
                || dto.getClickTarget() != null && dto.getClickTarget().length() > 200;
    }

    // =========================================================
    // NORMALIZE
    // =========================================================

    /** Trim + uppercase + gạch dưới hoá — đúng luật khai khoá trường (chữ HOA nối gạch dưới). */
    private String normalizeKey(String key) {
        if (key == null) {
            return null;
        }
        String upper = key.trim().toUpperCase();
        return upper.isEmpty() ? "" : upper.replaceAll(FIELD_KEY_REGEX, "_");
    }

    private String normalizeText(String value) {
        return value == null ? null : value.trim();
    }

    private String normalizeEnum(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    private void normalizeDto(DocFieldKeyDto dto) {
        dto.setFieldKey(normalizeKey(dto.getFieldKey()));
        dto.setLabelVi(normalizeText(dto.getLabelVi()));
        dto.setDataType(normalizeEnum(dto.getDataType()));
        dto.setStorage(ValidationUtils.isNullOrEmpty(dto.getStorage()) ? "ATTR" : normalizeEnum(dto.getStorage()));
        dto.setLinkType(normalizeEnum(dto.getLinkType()));
        dto.setSourceKind(normalizeEnum(dto.getSourceKind()));
        dto.setSourceRef(normalizeText(dto.getSourceRef()));
        if (ValidationUtils.isNullOrEmpty(dto.getSourceKind())) dto.setSourceRef(null);
        dto.setClickAction(normalizeEnum(dto.getClickAction()));
        dto.setClickTarget(normalizeText(dto.getClickTarget()));
        dto.setDescription(normalizeText(dto.getDescription()));
    }

    // =========================================================
    // MAP
    // =========================================================

    private DocFieldKeyDto toDtoWithUsage(DocFieldKey entity) {
        DocFieldKeyDto dto = docFieldKeyMapper.toDocFieldKeyDto(entity);
        dto.setUsedCount((int) docTypeFieldRepository.countDistinctDocTypeByFieldKey(entity.getFieldKey()));
        return dto;
    }

    /** Đếm "Dùng ở" theo lô cho cả trang kết quả tìm kiếm — 1 query thay vì N (tránh N+1). */
    private void attachUsedCounts(List<DocFieldKeyDto> dtos) {
        if (dtos.isEmpty()) {
            return;
        }
        List<String> keys = dtos.stream().map(DocFieldKeyDto::getFieldKey).toList();
        Map<String, Long> counts = docTypeFieldRepository.countDistinctDocTypeByFieldKeyIn(keys).stream()
                .collect(Collectors.toMap(row -> (String) row[0], row -> (Long) row[1]));
        for (DocFieldKeyDto dto : dtos) {
            dto.setUsedCount(counts.getOrDefault(dto.getFieldKey(), 0L).intValue());
        }
    }
}
