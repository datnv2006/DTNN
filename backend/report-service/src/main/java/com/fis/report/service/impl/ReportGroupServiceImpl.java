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
import com.fis.report.dto.ReportGroupDto;
import com.fis.report.entity.ReportGroup;
import com.fis.report.model.mapper.ReportGroupMapper;
import com.fis.report.model.request.ReportGroupFilterRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.report.repository.ReportConfigRepository;
import com.fis.report.repository.ReportGroupRepository;
import com.fis.report.service.ReportGroupService;
import com.fis.report.specification.ReportGroupSpecification;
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
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ nhóm báo cáo (cây phân cấp qua {@code PARENT_ID}).
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportGroupServiceImpl extends BaseServiceImpl<ReportGroup, Long, ReportGroupRepository>
        implements ReportGroupService {

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "reportGroupId");

    private final ReportGroupMapper mapper;
    private final ReportConfigRepository reportConfigRepository;
    private final MessageHelper messageHelper;

    @Override
    public ReportGroupDto create(ReportGroupDto dto) {
        log.info("Bắt đầu tạo nhóm báo cáo: {}", dto.getCode());
        validateRequired(dto);
        String code = dto.getCode().trim();
        // runUnscoped: check trùng phải thấy CẢ bản ghi của người khác (CLAUDE.md §16b).
        boolean duplicated = DataScopeContext.runUnscoped(() -> repo.existsByCodeIgnoreCase(code));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.duplicate", code));
        }

        ReportGroup entity = mapper.toEntity(dto);
        entity.setReportGroupId(null);
        entity.setCode(code);
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        Long parentId = DataScopeContext.runUnscoped(() -> resolveParent(dto.getParentId(), null));
        validateParentActive(parentId, entity.getStatus());
        entity.setParentId(parentId);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportGroup saved = repo.save(entity);
        log.info("Tạo nhóm báo cáo thành công: {}", saved.getCode());
        return withParentName(mapper.toDto(saved));
    }

    @Override
    public ReportGroupDto update(ReportGroupDto dto) {
        if (dto.getReportGroupId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.idRequired"));
        }
        log.info("Bắt đầu cập nhật nhóm báo cáo: {}", dto.getReportGroupId());
        ReportGroup entity = getForUpdate(dto.getReportGroupId());
        validateRequired(dto);

        String code = dto.getCode().trim();
        boolean duplicated = DataScopeContext.runUnscoped(
                () -> repo.existsByCodeIgnoreCaseAndReportGroupIdNot(code, dto.getReportGroupId()));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.duplicate", code));
        }
        if (Integer.valueOf(0).equals(dto.getStatus()) && !Integer.valueOf(0).equals(entity.getStatus())) {
            validateCanDeactivate(dto.getReportGroupId());
        }

        Integer status = dto.getStatus() != null ? dto.getStatus() : entity.getStatus();
        Long requestedParentId = dto.isParentIdSpecified() || dto.getParentId() != null
                ? dto.getParentId()
                : entity.getParentId();
        Long parentId = DataScopeContext.runUnscoped(
                () -> resolveParent(requestedParentId, dto.getReportGroupId()));
        validateParentActive(parentId, status);

        entity.setCode(code);
        entity.setName(dto.getName());
        entity.setDescription(dto.getDescription());
        entity.setParentId(parentId);
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportGroup saved = repo.save(entity);
        log.info("Cập nhật nhóm báo cáo thành công: {}", saved.getCode());
        return withParentName(mapper.toDto(saved));
    }

    @Override
    public void softDelete(Long id) {
        log.info("Bắt đầu xóa nhóm báo cáo: {}", id);
        ReportGroup entity = getForUpdate(id);
        validateCanDeactivate(id);
        entity.setStatus(0);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        log.info("Xóa nhóm báo cáo thành công: {}", id);
    }

    private void validateCanDeactivate(Long id) {
        // Đếm bản ghi con phải BỎ enforce, không thì con vô hình -> cho xóa cha -> mồ côi dữ liệu.
        if (DataScopeContext.runUnscoped(() -> reportConfigRepository.countByReportGroupIdAndStatus(id, 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.inUseByReport"));
        }
        if (DataScopeContext.runUnscoped(() -> repo.countByParentIdAndStatus(id, 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.hasChildren"));
        }
    }

    private void validateParentActive(Long parentId, Integer status) {
        if (parentId == null || !Integer.valueOf(1).equals(status)) {
            return;
        }

        ReportGroup parent = DataScopeContext.runUnscoped(
                () -> repo.findByReportGroupIdForUpdate(parentId)
                        .orElseThrow(() -> new ValidationException(
                                messageHelper.getMessage("reportGroup.validation.parentNotActive"))));
        if (!Integer.valueOf(1).equals(parent.getStatus())) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.parentNotActive"));
        }
    }

    private ReportGroup getForUpdate(Long id) {
        return repo.findByReportGroupIdForUpdate(id).orElseGet(() -> getOrThrowNotFound(id));
    }

    @Override
    @Transactional(readOnly = true)
    public ReportGroupDto getDetail(Long id) {
        return withParentName(mapper.toDto(getOrThrowNotFound(id)));
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<ReportGroupDto> search(SearchRequest<ReportGroupFilterRequest> request) {
        ReportGroupFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new ReportGroupFilterRequest();

        Specification<ReportGroup> spec = Specification.allOf(
                ReportGroupSpecification.hasCode(filter.getCode()),
                ReportGroupSpecification.hasName(filter.getName()),
                ReportGroupSpecification.hasStatus(filter.getStatus()));

        Page<ReportGroup> page = repo.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        PageableResponse<ReportGroupDto> response =
                PageableUtils.toPageableResponseWithListMapper(page, mapper::toDtos);
        fillParentNames(response.getContent());
        return response;
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getOptions() {
        return repo.findByStatusOrderByNameAsc(1).stream()
                .map(this::toOption)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getPath(Long groupId) {
        List<OptionResponse> path = new ArrayList<>();
        if (groupId == null) {
            return path;
        }
        Set<Long> seen = new HashSet<>();
        Long cursor = groupId;
        while (cursor != null && seen.add(cursor)) {
            ReportGroup group = repo.findById(cursor).orElse(null);
            if (group == null) {
                break;
            }
            path.add(toOption(group));
            cursor = group.getParentId();
        }
        Collections.reverse(path); // gốc -> nhóm hiện tại
        return path;
    }

    /**
     * Nạp theo id, không thấy thì 404.
     *
     * <p>CỐ Ý không bọc {@code runUnscoped}: bản ghi người dùng không được phép thấy thì trả
     * 404 là đúng ý (CLAUDE.md §16b).</p>
     */
    private ReportGroup getOrThrowNotFound(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportGroup.notFound", id)));
    }

    private OptionResponse toOption(ReportGroup group) {
        return OptionResponse.builder()
                .id(group.getReportGroupId())
                .code(group.getCode())
                .name(group.getName())
                .parentId(group.getParentId())
                .build();
    }

    /** Bổ sung tên nhóm cha cho cả trang bằng 1 query (tránh N+1 findById từng dòng). */
    private void fillParentNames(List<ReportGroupDto> dtos) {
        Set<Long> parentIds = dtos.stream()
                .map(ReportGroupDto::getParentId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (parentIds.isEmpty()) {
            return;
        }
        Map<Long, String> names = new HashMap<>();
        repo.findAllById(parentIds).forEach(g -> names.put(g.getReportGroupId(), g.getName()));
        dtos.forEach(dto -> {
            if (dto.getParentId() != null) {
                dto.setParentName(names.get(dto.getParentId()));
            }
        });
    }

    /**
     * Kiểm tra nhóm cha: tồn tại, khác chính nó, và không tạo vòng lặp phân cấp
     * (cha không được là con cháu của nhóm đang sửa).
     */
    private Long resolveParent(Long parentId, Long selfId) {
        if (parentId == null) {
            return null;
        }
        if (parentId.equals(selfId)) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.parentIsSelf"));
        }
        getOrThrowNotFound(parentId); // đảm bảo nhóm cha tồn tại
        if (selfId == null) {
            return parentId;
        }

        Set<Long> seen = new HashSet<>();
        Long cursor = parentId;
        while (cursor != null && seen.add(cursor)) {
            if (cursor.equals(selfId)) {
                throw new ValidationException(messageHelper.getMessage("reportGroup.validation.parentCycle"));
            }
            cursor = repo.findById(cursor).map(ReportGroup::getParentId).orElse(null);
        }
        return parentId;
    }

    /** Bổ sung tên nhóm cha để hiển thị. */
    private ReportGroupDto withParentName(ReportGroupDto dto) {
        if (dto != null && dto.getParentId() != null) {
            repo.findById(dto.getParentId()).ifPresent(parent -> dto.setParentName(parent.getName()));
        }
        return dto;
    }

    private void validateRequired(ReportGroupDto dto) {
        if (ValidationUtils.isBlank(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.code.required"));
        }
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportGroup.validation.name.required"));
        }
    }
}
