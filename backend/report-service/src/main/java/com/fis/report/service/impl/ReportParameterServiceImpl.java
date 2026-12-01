package com.fis.report.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import com.fis.report.model.response.OptionResponse;
import com.fis.report.dto.ReportParameterConfigDto;
import com.fis.report.dto.ReportParameterDto;
import com.fis.report.entity.ReportParameter;
import com.fis.report.entity.ReportParameterConfig;
import com.fis.report.model.mapper.ReportParameterMapper;
import com.fis.report.repository.ReportParameterConfigRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.ReportParameterService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Nghiệp vụ tham số báo cáo — mỗi tham số là một ô trên lưới form động của màn Xem/Xuất báo cáo.
 *
 * <p>KHÔNG kế thừa {@code BaseServiceImpl}: tham số luôn được thao tác theo báo cáo cha, không có
 * nhu cầu CRUD generic theo id đơn lẻ.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportParameterServiceImpl implements ReportParameterService {

    private static final int MAX_POSITION_X = 20;
    private static final int MAX_POSITION_Y = 4;

    private final ReportParameterRepository repository;
    private final ReportParameterConfigRepository configRepository;
    private final ReportParameterMapper mapper;
    private final MessageHelper messageHelper;

    private record Position(int row, int column) {
    }

    private ReportParameter getOrThrow(Long id) {
        return repository.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportParameter.notFound", id)));
    }

    private ReportParameterDto toDtoWithConfigs(ReportParameter e) {
        ReportParameterDto dto = mapper.toDto(e);
        dto.setParamConfigs(configRepository.findByReportParameterIdAndStatus(e.getReportParameterId(), 1).stream()
                .map(ReportParameterServiceImpl::toConfigDto).toList());
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReportParameterDto> listByReport(Long reportConfigId) {
        List<ReportParameter> params = repository.findByReportConfigIdAndStatusOrderByPositionXAscPositionYAsc(reportConfigId, 1);
        if (params.isEmpty()) {
            return List.of();
        }
        // Nạp toàn bộ config của các tham số trong 1 query rồi gom nhóm (tránh N+1).
        List<Long> ids = params.stream().map(ReportParameter::getReportParameterId).toList();
        Map<Long, List<ReportParameterConfigDto>> byParam = configRepository.findByReportParameterIdInAndStatus(ids, 1).stream()
                .collect(Collectors.groupingBy(ReportParameterConfig::getReportParameterId,
                        Collectors.mapping(ReportParameterServiceImpl::toConfigDto, Collectors.toList())));
        return params.stream().map(p -> {
            ReportParameterDto dto = mapper.toDto(p);
            dto.setParamConfigs(byParam.getOrDefault(p.getReportParameterId(), List.of()));
            return dto;
        }).toList();
    }

    private static ReportParameterConfigDto toConfigDto(ReportParameterConfig c) {
        return ReportParameterConfigDto.builder()
                .reportParameterConfigId(c.getReportParameterConfigId())
                .code(c.getCode()).type(c.getType()).value(c.getValue())
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public ReportParameterDto getDetail(Long reportParameterId) {
        return toDtoWithConfigs(getOrThrow(reportParameterId));
    }

    @Override
    public ReportParameterDto create(ReportParameterDto dto) {
        log.info("Bắt đầu tạo tham số báo cáo: {}", dto.getHiddenName());
        validateRequired(dto);
        Position requestedPosition = validatePosition(dto);
        if (dto.getReportConfigId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.report.required"));
        }
        // runUnscoped: check trùng phải thấy CẢ bản ghi của người khác (CLAUDE.md §16b).
        String hiddenName = dto.getHiddenName().trim();
        boolean duplicated = DataScopeContext.runUnscoped(() -> repository
                .existsByReportConfigIdAndHiddenNameIgnoreCaseAndStatus(dto.getReportConfigId(), hiddenName, 1));
        if (duplicated) {
            throw new ValidationException(
                    messageHelper.getMessage("reportParameter.validation.hiddenName.duplicate",
                            dto.getHiddenName()));
        }
        validateOrgUnit(dto.getReportConfigId(), null, dto);

        List<ReportParameter> activeParameters = requestedPosition == null
                ? List.of()
                : DataScopeContext.runUnscoped(
                        () -> repository.findByReportConfigIdAndStatus(dto.getReportConfigId(), 1));
        ReportParameter conflict = activeParameters.stream()
                .filter(parameter -> isAtPosition(parameter, requestedPosition))
                .findFirst()
                .orElse(null);
        Position conflictPosition = conflict == null
                ? null
                : findPositionForDisplacedParameter(activeParameters, requestedPosition);

        ReportParameter e = new ReportParameter();
        e.setReportConfigId(dto.getReportConfigId());
        e.setHiddenName(dto.getHiddenName().trim());
        applyFields(e, dto);
        e.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        e.setCreatedBy(CoreUtils.getUsername());
        e.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        if (conflict != null) {
            conflict.setPositionX(conflictPosition.row());
            conflict.setPositionY(conflictPosition.column());
            repository.save(conflict);
        }
        ReportParameter saved = repository.save(e);
        syncConfigs(saved.getReportParameterId(), dto.getParamConfigs());
        return toDtoWithConfigs(getOrThrow(saved.getReportParameterId()));
    }

    @Override
    public ReportParameterDto update(ReportParameterDto dto) {
        if (dto.getReportParameterId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.idRequired"));
        }
        ReportParameter crn = getOrThrow(dto.getReportParameterId());
        validateRequired(dto);
        validatePosition(dto);
        validateOrgUnit(crn.getReportConfigId(), crn.getReportParameterId(), dto);
        // Đổi chỗ nếu vị trí mới trùng tham số khác.
        Integer oldX = crn.getPositionX();
        Integer oldY = crn.getPositionY();
        if (dto.getPositionX() != null && dto.getPositionY() != null) {
            List<ReportParameter> activeParameters = DataScopeContext.runUnscoped(
                    () -> repository.findByReportConfigIdAndStatus(crn.getReportConfigId(), 1));
            Position requestedPosition = new Position(dto.getPositionX(), dto.getPositionY());
            activeParameters.stream()
                    .filter(parameter -> !Objects.equals(
                            parameter.getReportParameterId(), crn.getReportParameterId()))
                    .filter(parameter -> isAtPosition(parameter, requestedPosition))
                    .findFirst()
                    .ifPresent(conflict -> {
                        Position displacedPosition = oldX != null && oldY != null
                                ? new Position(oldX, oldY)
                                : findPositionForDisplacedParameter(activeParameters, requestedPosition);
                        conflict.setPositionX(displacedPosition.row());
                        conflict.setPositionY(displacedPosition.column());
                        repository.save(conflict);
                    });
        }
        applyFields(crn, dto);
        if (dto.getStatus() != null) {
            crn.setStatus(dto.getStatus());
        }
        crn.setUpdatedBy(CoreUtils.getUsername());
        crn.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        ReportParameter saved = repository.save(crn);
        syncConfigs(saved.getReportParameterId(), dto.getParamConfigs());
        return toDtoWithConfigs(getOrThrow(saved.getReportParameterId()));
    }

    @Override
    public void softDelete(Long reportParameterId) {
        log.info("Bắt đầu xóa tham số báo cáo: {}", reportParameterId);
        ReportParameter e = getOrThrow(reportParameterId);
        e.setStatus(0);
        e.setUpdatedBy(CoreUtils.getUsername());
        e.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repository.save(e);
        log.info("Xóa tham số báo cáo thành công: {}", reportParameterId);
    }

    @Override
    @Transactional(readOnly = true)
    public Long checkPosition(ReportParameterDto dto) {
        Position position = validatePosition(dto);
        if (position == null || dto.getReportConfigId() == null) {
            return null;
        }
        Long excludeId = dto.getReportParameterId() != null ? dto.getReportParameterId() : -1L;
        return DataScopeContext.runUnscoped(() ->
                repository.findFirstByReportConfigIdAndPositionXAndPositionYAndStatusAndReportParameterIdNot(
                        dto.getReportConfigId(), position.row(), position.column(), 1, excludeId))
                .map(ReportParameter::getReportParameterId)
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getRefreshByOptions(Long reportConfigId) {
        return repository.findByReportConfigIdAndStatusOrderByPositionXAscPositionYAsc(reportConfigId, 1).stream()
                .map(p -> OptionResponse.builder().id(p.getReportParameterId()).code(p.getHiddenName()).name(p.getName()).build())
                .toList();
    }

    /** Thay toàn bộ cấu hình nguồn API của tham số (xóa mềm cũ → chèn mới). */
    private void syncConfigs(Long reportParameterId, List<ReportParameterConfigDto> configs) {
        List<ReportParameterConfig> existing = configRepository.findByReportParameterIdAndStatus(reportParameterId, 1);
        for (ReportParameterConfig c : existing) {
            c.setStatus(0);
        }
        configRepository.saveAll(existing);
        if (configs == null) {
            return;
        }
        List<ReportParameterConfig> toInsert = configs.stream()
                .filter(cfg -> !ValidationUtils.isBlank(cfg.getCode()))
                .map(cfg -> ReportParameterConfig.builder()
                        .reportParameterId(reportParameterId)
                        .code(cfg.getCode().trim())
                        .type(cfg.getType() != null ? cfg.getType() : 1)
                        .value(cfg.getValue())
                        .status(1)
                        .build())
                .toList();
        configRepository.saveAll(toInsert);
    }

    private void applyFields(ReportParameter e, ReportParameterDto d) {
        e.setName(d.getName());
        e.setType(d.getType());
        e.setDefaultValue(d.getDefaultValue());
        e.setDescription(d.getDescription());
        e.setElementType(d.getElementType());
        e.setReportApiId(d.getReportApiId());
        e.setRequired(d.getRequired());
        e.setFormat(d.getFormat());
        e.setDisable(d.getDisable());
        e.setPositionX(d.getPositionX());
        e.setPositionY(d.getPositionY());
        e.setBindingValue(d.getBindingValue());
        e.setBindingLabel(d.getBindingLabel());
        e.setBindingParent(d.getBindingParent());
        e.setColumnsShow(d.getColumnsShow());
        e.setHeadersShow(d.getHeadersShow());
        e.setSizeColumnsShow(d.getSizeColumnsShow());
        e.setHidden(d.getHidden());
        e.setShowLabel(d.getShowLabel());
        e.setScriptOnChange(d.getScriptOnChange());
        // Load-then-copy: thêm cột mà quên dòng ở đây thì lưu xong đọc lại vẫn null, không lỗi nào báo.
        e.setParamUsage(d.getParamUsage() == null || d.getParamUsage().isBlank() ? null : d.getParamUsage().trim());
        e.setIsOrgUnit(d.getIsOrgUnit());
    }

    private Position validatePosition(ReportParameterDto dto) {
        Integer row = dto.getPositionX();
        Integer column = dto.getPositionY();
        if ((row == null) != (column == null)) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportParameter.validation.position.requiredTogether"));
        }
        if (row == null) {
            return null;
        }
        if (row < 1 || row > MAX_POSITION_X || column < 1 || column > MAX_POSITION_Y) {
            throw new ValidationException(messageHelper.getMessage(
                    "reportParameter.validation.position.outOfRange"));
        }
        return new Position(row, column);
    }

    private Position findPositionForDisplacedParameter(
            List<ReportParameter> activeParameters, Position requestedPosition) {
        int maxRow = activeParameters.stream()
                .map(ReportParameter::getPositionX)
                .filter(Objects::nonNull)
                .max(Integer::compareTo)
                .orElse(0);
        if (maxRow < MAX_POSITION_X) {
            return new Position(maxRow + 1, 1);
        }

        Set<Position> occupied = activeParameters.stream()
                .filter(parameter -> parameter.getPositionX() != null && parameter.getPositionY() != null)
                .map(parameter -> new Position(parameter.getPositionX(), parameter.getPositionY()))
                .collect(Collectors.toCollection(HashSet::new));
        occupied.add(requestedPosition);
        for (int row = 1; row <= MAX_POSITION_X; row++) {
            for (int column = 1; column <= MAX_POSITION_Y; column++) {
                Position candidate = new Position(row, column);
                if (!occupied.contains(candidate)) {
                    return candidate;
                }
            }
        }
        throw new ValidationException(messageHelper.getMessage(
                "reportParameter.validation.position.gridFull"));
    }

    private static boolean isAtPosition(ReportParameter parameter, Position position) {
        return position != null
                && Objects.equals(parameter.getPositionX(), position.row())
                && Objects.equals(parameter.getPositionY(), position.column());
    }

    /**
     * Mỗi báo cáo tối đa MỘT tham số Đơn vị — nó quyết định {@code ORG_ID} của bản báo cáo, có 2 thì không biết lấy
     * cái nào. Bọc {@code runUnscoped}: phải thấy cả tham số mà phân quyền dữ liệu che đi (CLAUDE.md §16b).
     */
    private void validateOrgUnit(Long reportConfigId, Long selfId, ReportParameterDto dto) {
        if (!Integer.valueOf(1).equals(dto.getIsOrgUnit())) {
            return;
        }
        DataScopeContext.runUnscoped(() -> repository.findByReportConfigIdAndStatus(reportConfigId, 1)).stream()
                .filter(p -> Integer.valueOf(1).equals(p.getIsOrgUnit()) && !p.getReportParameterId().equals(selfId))
                .findFirst()
                .ifPresent(other -> {
                    throw new ValidationException(messageHelper.getMessage(
                            "reportParameter.validation.orgUnit.duplicate", other.getName()));
                });
    }

    private void validateRequired(ReportParameterDto dto) {
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.name.required"));
        }
        if (ValidationUtils.isBlank(dto.getHiddenName())) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.hiddenName.required"));
        }
        if (ValidationUtils.isBlank(dto.getElementType())) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.elementType.required"));
        }
        if (ValidationUtils.isBlank(dto.getType())) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.type.required"));
        }
        String usage = dto.getParamUsage() == null ? "" : dto.getParamUsage().trim();
        if (!usage.isEmpty() && !PARAM_USAGES.contains(usage)) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.usage.invalid", usage));
        }
        if (dto.getIsOrgUnit() != null && dto.getIsOrgUnit() != 0 && dto.getIsOrgUnit() != 1) {
            throw new ValidationException(messageHelper.getMessage("reportParameter.validation.orgUnit.invalid"));
        }
    }

    /** Khớp CHECK {@code CK_REPORT_PARAMETER_2}. */
    private static final Set<String> PARAM_USAGES = Set.of("BOTH", "SEARCH", "CREATE");
}
