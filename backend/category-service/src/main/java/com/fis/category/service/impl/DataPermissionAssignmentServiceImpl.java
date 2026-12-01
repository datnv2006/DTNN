package com.fis.category.service.impl;

import com.business.common.repository.ApDomainRepository;
import com.fis.category.dto.DataPermissionAssignmentDto;
import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.entity.DataPermissionAssignment;
import com.fis.category.entity.DataPermissionRule;
import com.fis.category.model.mapper.DataPermissionAssignmentMapper;
import com.fis.category.model.mapper.DataPermissionRuleMapper;
import com.fis.category.model.request.DataPermissionAssignmentFilterRequest;
import com.fis.category.repository.DataPermissionAssignmentRepository;
import com.fis.category.repository.DataPermissionJdbcReader;
import com.fis.category.repository.DataPermissionRuleRepository;
import com.fis.category.service.DataPermissionAssignmentService;
import com.fis.category.specification.DataPermissionAssignmentSpecification;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.service.impl.BaseServiceImpl;
import com.fis.data.util.JpaOrderUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * CRUD assignment + resolve rule hiệu lực (có cache) cho đường enforcement.
 * v1 chỉ xử lý SUBJECT_TYPE = GLOBAL và USER.
 *
 * @author system
 * @since 2026-08-04
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DataPermissionAssignmentServiceImpl
        extends BaseServiceImpl<DataPermissionAssignment, Long, DataPermissionAssignmentRepository>
        implements DataPermissionAssignmentService {

    private static final String SUBJECT_GLOBAL = "GLOBAL";
    /** Loại đối tượng code resolve được; loại nào được chọn trên màn do AP_DOMAIN DP_SUBJECT_TYPE bật/tắt. */
    private static final Set<String> SUPPORTED_SUBJECT_TYPES = Set.of(SUBJECT_GLOBAL, "USER");
    private static final String SUBJECT_TYPE_DOMAIN = "DP_SUBJECT_TYPE";
    private static final String NO_USER = "-";

    private final MessageHelper messageHelper;
    private final DataPermissionAssignmentMapper assignmentMapper;
    private final DataPermissionRuleMapper ruleMapper;
    private final DataPermissionRuleRepository ruleRepository;
    private final DataPermissionJdbcReader jdbcReader;
    private final DataPermissionCacheHelper cacheHelper;
    private final EntityManager entityManager;
    private final ApDomainRepository apDomainRepository;

    @Override
    @Transactional(readOnly = true)
    public DataPermissionAssignmentDto getAssignmentById(Long id) {
        return withRuleInfo(assignmentMapper.toDataPermissionAssignmentDto(findOrThrow(id)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<DataPermissionAssignmentDto> searchAssignments(
            SearchRequest<DataPermissionAssignmentFilterRequest> request) {
        DataPermissionAssignmentFilterRequest filter = request.getFilter() != null ? request.getFilter()
                : new DataPermissionAssignmentFilterRequest();

        Specification<DataPermissionAssignment> spec = DataPermissionAssignmentSpecification
                .hasKeyword(filter.getKeyword())
                .and(DataPermissionAssignmentSpecification.hasEntityName(filter.getEntityName()))
                .and(DataPermissionAssignmentSpecification.hasSubjectType(filter.getSubjectType()))
                .and(DataPermissionAssignmentSpecification.hasSubjectId(filter.getSubjectId()))
                .and(DataPermissionAssignmentSpecification.hasRuleId(filter.getRuleId()))
                .and(DataPermissionAssignmentSpecification.hasStatus(filter.getStatus()));

        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1);
            size = request.getPagination().getSize();
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Direction.ASC, "entityName").and(Sort.by(Sort.Direction.ASC, "priority")));
        if (!CollectionUtils.isEmpty(request.getSorts())) {
            pageable = PageRequest.of(page, size, JpaOrderUtils.buildSort(request.getSorts()));
        }

        Page<DataPermissionAssignment> result = repo.findAll(spec, pageable);
        List<DataPermissionAssignmentDto> content = assignmentMapper
                .toDataPermissionAssignmentDtos(result.getContent());
        fillRuleInfo(content);

        return PageableResponse.<DataPermissionAssignmentDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .pageSize(result.getSize())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Override
    public DataPermissionAssignmentDto addNewAssignment(DataPermissionAssignmentDto dto) {
        DataPermissionRule rule = validateCommon(dto);
        DataPermissionAssignment entity = assignmentMapper.toDataPermissionAssignmentEntity(dto);
        entity.setId(null);
        entity.setSubjectType(dto.getSubjectType().trim().toUpperCase());
        entity.setSubjectId(resolveSubjectId(dto));
        entity.setEntityName(dto.getEntityName().trim().toUpperCase());
        ensureNotDuplicated(entity, rule);
        entity.setPriority(dto.getPriority() == null ? 100 : dto.getPriority());
        entity.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        DataPermissionAssignment saved = repo.save(entity);
        cacheHelper.invalidateAfterCommit(saved.getEntityName(), false);
        log.info("Đã gán rule {} cho {}/{} trên bảng {}", saved.getRuleId(), saved.getSubjectType(),
                saved.getSubjectId(), saved.getEntityName());
        return withRuleInfo(assignmentMapper.toDataPermissionAssignmentDto(saved));
    }

    @Override
    public DataPermissionAssignmentDto updateAssignment(DataPermissionAssignmentDto dto) {
        if (dto.getId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionAssignment.validation.id.required"));
        }
        DataPermissionAssignment existing = findOrThrow(dto.getId());
        DataPermissionRule rule = validateCommon(dto);

        String previousEntity = existing.getEntityName();
        existing.setSubjectType(dto.getSubjectType().trim().toUpperCase());
        existing.setSubjectId(resolveSubjectId(dto));
        existing.setEntityName(dto.getEntityName().trim().toUpperCase());
        existing.setRuleId(dto.getRuleId());
        ensureNotDuplicated(existing, rule);
        if (dto.getPriority() != null) {
            existing.setPriority(dto.getPriority());
        }
        if (dto.getStatus() != null) {
            existing.setStatus(dto.getStatus());
        }
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        DataPermissionAssignment saved = repo.save(existing);
        cacheHelper.invalidateAfterCommit(previousEntity, false);
        cacheHelper.invalidateAfterCommit(saved.getEntityName(), false);
        return withRuleInfo(assignmentMapper.toDataPermissionAssignmentDto(saved));
    }

    @Override
    public void deleteAssignment(Long id) {
        DataPermissionAssignment existing = findOrThrow(id);
        repo.deleteById(id);
        cacheHelper.invalidateAfterCommit(existing.getEntityName(), false);
        log.info("Đã xóa assignment phân quyền dữ liệu id={}", id);
    }

    @Override
    public DataPermissionAssignmentDto toggleStatus(Long id) {
        DataPermissionAssignment existing = findOrThrow(id);
        existing.setStatus(existing.getStatus() != null && existing.getStatus() == 1 ? 0 : 1);
        existing.setUpdatedBy(CoreUtils.getUsername());
        existing.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        DataPermissionAssignment saved = repo.save(existing);
        cacheHelper.invalidateAfterCommit(saved.getEntityName(), false);
        return withRuleInfo(assignmentMapper.toDataPermissionAssignmentDto(saved));
    }

    /**
     * Đọc qua {@link DataPermissionJdbcReader} (connection JDBC riêng), KHÔNG qua
     * JPA repository:
     * method này được gọi từ trong {@code StatementInspector.inspect()} — lúc
     * Hibernate đang chuẩn bị
     * một statement khác — nên không được tái nhập vào session hiện tại.
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public List<DataPermissionRuleDto> resolveEffectiveRules(String entityName, String userId) {
        String entity = entityName == null ? "" : entityName.trim().toUpperCase();
        String userKey = ValidationUtils.isNullOrEmpty(userId) ? NO_USER : userId;

        String cacheKey = cacheHelper.effectiveRulesKey(entity, userKey);
        EffectiveRules cached = cacheHelper.read(cacheKey, EffectiveRules.class);
        if (cached != null && cached.getRules() != null) {
            return cached.getRules();
        }

        List<DataPermissionRuleDto> rules = jdbcReader.findEffectiveRules(entity, userKey);
        cacheHelper.write(cacheKey, new EffectiveRules(rules));
        return rules;
    }

    // ------------------------------------------------------------------ helpers

    private DataPermissionAssignment findOrThrow(Long id) {
        return repo.findById(id).orElseThrow(() -> new ValidationException(
                messageHelper.getMessage("dataPermissionAssignment.notFound", id)));
    }

    /** Loại đối tượng đang bật ở AP_DOMAIN (VALUE, thiếu thì CODE) — cùng nguồn với radio trên màn. */
    private Set<String> activeSubjectTypes() {
        return DataScopeContext.runUnscoped(() -> apDomainRepository.findByTypeActive(SUBJECT_TYPE_DOMAIN)).stream()
                .map(d -> ValidationUtils.isNullOrEmpty(d.getValue()) ? d.getCode() : d.getValue())
                .map(v -> v.trim().toUpperCase())
                .collect(Collectors.toSet());
    }

    private DataPermissionRule validateCommon(DataPermissionAssignmentDto dto) {
        if (ValidationUtils.isNullOrEmpty(dto.getSubjectType())) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionAssignment.validation.subjectType.required"));
        }
        String subjectType = dto.getSubjectType().trim().toUpperCase();
        if (!SUPPORTED_SUBJECT_TYPES.contains(subjectType) || !activeSubjectTypes().contains(subjectType)) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionAssignment.validation.subjectType.unsupported", subjectType));
        }
        if ("USER".equals(subjectType) && ValidationUtils.isNullOrEmpty(dto.getSubjectId())) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionAssignment.validation.subjectId.required"));
        }
        if (dto.getRuleId() == null) {
            throw new ValidationException(
                    messageHelper.getMessage("dataPermissionAssignment.validation.ruleId.required"));
        }
        // Khóa dòng rule để hai phiên gán cùng rule xếp hàng, không cùng vượt qua kiểm tra trùng.
        DataPermissionRule rule = DataScopeContext.runUnscoped(
                () -> entityManager.find(DataPermissionRule.class, dto.getRuleId(), LockModeType.PESSIMISTIC_WRITE));
        if (rule == null || rule.getStatus() == null || rule.getStatus() != 1) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionAssignment.validation.rule.notFoundOrInactive", dto.getRuleId()));
        }
        if (ValidationUtils.isNullOrEmpty(dto.getEntityName())) {
            dto.setEntityName(rule.getEntityName());
        } else if (!rule.getEntityName().equalsIgnoreCase(dto.getEntityName().trim())) {
            throw new ValidationException(messageHelper.getMessage(
                    "dataPermissionAssignment.validation.entityName.mismatch",
                    dto.getEntityName(), rule.getEntityName()));
        }
        return rule;
    }

    /** Chặn trước UK_DATA_PERMISSION_ASSIGNMENT_1 (SUBJECT_TYPE, SUBJECT_ID, ENTITY_NAME, RULE_ID). */
    private void ensureNotDuplicated(DataPermissionAssignment target, DataPermissionRule rule) {
        boolean duplicated = DataScopeContext.runUnscoped(() -> target.getId() == null
                ? repo.existsBySubjectTypeAndSubjectIdAndEntityNameAndRuleId(target.getSubjectType(),
                        target.getSubjectId(), target.getEntityName(), target.getRuleId())
                : repo.existsBySubjectTypeAndSubjectIdAndEntityNameAndRuleIdAndIdNot(target.getSubjectType(),
                        target.getSubjectId(), target.getEntityName(), target.getRuleId(), target.getId()));
        if (!duplicated) {
            return;
        }
        String messageKey = SUBJECT_GLOBAL.equals(target.getSubjectType())
                ? "dataPermissionAssignment.validation.duplicated.global"
                : "dataPermissionAssignment.validation.duplicated.user";
        throw new ValidationException(messageHelper.getMessage(messageKey,
                ruleLabel(rule), target.getEntityName(), target.getSubjectId()));
    }

    /** Rule cũ có thể thiếu tên → lùi về mã, rồi id. */
    private static String ruleLabel(DataPermissionRule rule) {
        if (!ValidationUtils.isNullOrEmpty(rule.getRuleName())) {
            return rule.getRuleName();
        }
        if (!ValidationUtils.isNullOrEmpty(rule.getRuleCode())) {
            return rule.getRuleCode();
        }
        return String.valueOf(rule.getId());
    }

    /** GLOBAL áp cho mọi user nên không mang subjectId. */
    private String resolveSubjectId(DataPermissionAssignmentDto dto) {
        String subjectType = dto.getSubjectType().trim().toUpperCase();
        if (SUBJECT_GLOBAL.equals(subjectType)) {
            return null;
        }
        return dto.getSubjectId() == null ? null : dto.getSubjectId().trim();
    }

    private DataPermissionAssignmentDto withRuleInfo(DataPermissionAssignmentDto dto) {
        fillRuleInfo(List.of(dto));
        return dto;
    }

    private void fillRuleInfo(List<DataPermissionAssignmentDto> items) {
        if (CollectionUtils.isEmpty(items)) {
            return;
        }
        List<Long> ids = items.stream().map(DataPermissionAssignmentDto::getRuleId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, DataPermissionRule> byId = DataScopeContext.runUnscoped(
                () -> ruleRepository.findAllById(ids).stream()
                        .collect(Collectors.toMap(DataPermissionRule::getId, Function.identity())));
        items.forEach(dto -> {
            DataPermissionRule rule = byId.get(dto.getRuleId());
            if (rule != null) {
                dto.setRuleCode(rule.getRuleCode());
                dto.setRuleName(rule.getRuleName());
            }
        });
    }
}
