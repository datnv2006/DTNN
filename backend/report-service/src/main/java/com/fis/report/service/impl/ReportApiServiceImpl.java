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
import com.fis.report.dto.ReportApiDto;
import com.fis.report.entity.ReportApi;
import com.fis.report.entity.ReportApiParam;
import com.fis.report.model.mapper.ReportApiMapper;
import com.fis.report.model.request.ReportApiFilterRequest;
import com.fis.report.model.response.OptionResponse;
import com.fis.report.repository.ReportApiParamRepository;
import com.fis.report.repository.ReportApiRepository;
import com.fis.report.repository.ReportParameterRepository;
import com.fis.report.service.ReportApiService;
import com.fis.report.specification.ReportApiSpecification;
import com.fis.report.utils.SqlParameterParser;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Nghiệp vụ nguồn API cấp dữ liệu cho tham số báo cáo.
 *
 * <p>Tham số con ({@code REPORT_API_PARAM}) <b>không nhập tay</b> — chúng được suy ra từ
 * placeholder trong {@code CONTENTS} mỗi lần lưu, xem {@link #syncParams}.</p>
 */
@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class ReportApiServiceImpl extends BaseServiceImpl<ReportApi, Long, ReportApiRepository>
        implements ReportApiService {

    /** type 1 = JSON tĩnh, 2 = SQL, 3 = REST, 4 = Oracle procedure trả SYS_REFCURSOR. */
    public static final int TYPE_JSON = 1;
    public static final int TYPE_SQL = 2;
    public static final int TYPE_REST = 3;
    public static final int TYPE_PROCEDURE = 4;

    private static final Sort DEFAULT_SORT = Sort.by(Sort.Direction.DESC, "reportApiId");

    private static final Pattern PROCEDURE_PARAM = Pattern.compile(":(\\w+)", Pattern.MULTILINE);
    private static final Pattern REST_PARAM = Pattern.compile("\\{\\s*(\\w+)\\s*\\}", Pattern.MULTILINE);

    private final ReportApiMapper mapper;
    private final ReportApiParamRepository paramRepository;
    private final ReportParameterRepository reportParameterRepository;
    private final MessageHelper messageHelper;

    /** Trích danh sách mã tham số từ nội dung theo loại (giữ thứ tự, khử trùng). */
    public static Set<String> parseParamCodes(String contents, Integer type) {
        Set<String> codes = new LinkedHashSet<>();
        if (contents == null || type == null || type == TYPE_JSON) {
            return codes;
        }
        if (type == TYPE_SQL) {
            codes.addAll(SqlParameterParser.parse(contents).parameters());
            return codes;
        }
        Pattern pattern = null;
        if (type == TYPE_PROCEDURE) {
            pattern = PROCEDURE_PARAM;
        } else if (type == TYPE_REST) {
            pattern = REST_PARAM;
        }
        if (pattern == null) {
            return codes;
        }
        Matcher matcher = pattern.matcher(contents);
        while (matcher.find()) {
            codes.add(matcher.group(1));
        }
        return codes;
    }

    @Override
    public ReportApiDto create(ReportApiDto dto) {
        log.info("Bắt đầu tạo nguồn API báo cáo: {}", dto.getCode());
        validateRequired(dto);
        String code = dto.getCode().trim();
        if (Boolean.TRUE.equals(DataScopeContext.runUnscoped(() -> repo.existsByCodeIgnoreCase(code)))) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.duplicate", code));
        }

        ReportApi entity = mapper.toEntity(dto);
        entity.setReportApiId(null);
        entity.setCode(code);
        entity.setStatus(dto.getStatus() != null ? dto.getStatus() : 1);
        entity.setCreatedBy(CoreUtils.getUsername());
        entity.setCreatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportApi saved = repo.save(entity);
        syncParams(saved.getReportApiId(), saved.getContents(), saved.getType());
        log.info("Tạo nguồn API báo cáo thành công: {}", saved.getCode());
        return loadDetail(saved.getReportApiId());
    }

    @Override
    public ReportApiDto update(ReportApiDto dto) {
        if (dto.getReportApiId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.idRequired"));
        }
        log.info("Bắt đầu cập nhật nguồn API báo cáo: {}", dto.getReportApiId());
        ReportApi entity = getOrThrowNotFound(dto.getReportApiId());
        validateRequired(dto);

        String code = dto.getCode().trim();
        boolean duplicated = DataScopeContext.runUnscoped(
                () -> repo.existsByCodeIgnoreCaseAndReportApiIdNot(code, dto.getReportApiId()));
        if (duplicated) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.duplicate", code));
        }
        if (Integer.valueOf(0).equals(dto.getStatus()) && !Integer.valueOf(0).equals(entity.getStatus())) {
            validateCanDeactivate(dto.getReportApiId());
        }

        entity.setCode(code);
        entity.setName(dto.getName());
        entity.setDescription(dto.getDescription());
        entity.setType(dto.getType());
        entity.setContents(dto.getContents());
        entity.setReportConnectionId(dto.getReportConnectionId());
        if (dto.getStatus() != null) {
            entity.setStatus(dto.getStatus());
        }
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));

        ReportApi saved = repo.save(entity);
        syncParams(saved.getReportApiId(), saved.getContents(), saved.getType());
        log.info("Cập nhật nguồn API báo cáo thành công: {}", saved.getCode());
        return loadDetail(saved.getReportApiId());
    }

    @Override
    public void softDelete(Long id) {
        log.info("Bắt đầu xóa nguồn API báo cáo: {}", id);
        ReportApi entity = getOrThrowNotFound(id);
        validateCanDeactivate(id);
        entity.setStatus(0);
        entity.setUpdatedBy(CoreUtils.getUsername());
        entity.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        repo.save(entity);
        log.info("Xóa nguồn API báo cáo thành công: {}", id);
    }

    private void validateCanDeactivate(Long id) {
        if (DataScopeContext.runUnscoped(() -> reportParameterRepository.countByReportApiIdAndStatus(id, 1)) > 0) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.inUseByParameter"));
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ReportApiDto getDetail(Long id) {
        return loadDetail(id);
    }

    /** Dùng chung cho getDetail và create/update (gọi nội bộ, đã nằm trong transaction của create/update). */
    private ReportApiDto loadDetail(Long id) {
        ReportApiDto dto = mapper.toDto(getOrThrowNotFound(id));
        List<String> paramCodes = paramRepository.findByReportApiIdAndStatusOrderByCodeAsc(id, 1).stream()
                .map(ReportApiParam::getCode)
                .toList();
        dto.setParamCodes(paramCodes);
        return dto;
    }

    @Override
    @Transactional(readOnly = true)
    public PageableResponse<ReportApiDto> search(SearchRequest<ReportApiFilterRequest> request) {
        ReportApiFilterRequest filter = request.getFilter() != null
                ? request.getFilter()
                : new ReportApiFilterRequest();

        Specification<ReportApi> spec = Specification.allOf(
                ReportApiSpecification.hasCode(filter.getCode()),
                ReportApiSpecification.hasName(filter.getName()),
                ReportApiSpecification.hasType(filter.getType()),
                ReportApiSpecification.hasStatus(filter.getStatus()),
                ReportApiSpecification.hasReportConnectionId(filter.getReportConnectionId()));

        Page<ReportApi> page = repo.findAll(spec, SearchPageUtils.toPageable(request, DEFAULT_SORT));
        return PageableUtils.toPageableResponseWithListMapper(page, mapper::toDtos);
    }

    @Override
    @Transactional(readOnly = true)
    public List<OptionResponse> getOptions() {
        return repo.findByStatusOrderByNameAsc(1).stream()
                .map(api -> OptionResponse.builder()
                        .id(api.getReportApiId())
                        .code(api.getCode())
                        .name(api.getName())
                        .build())
                .toList();
    }

    /**
     * Nạp theo id, không thấy thì 404 (CỐ Ý không bọc {@code runUnscoped} — xem CLAUDE.md §16b).
     */
    private ReportApi getOrThrowNotFound(Long id) {
        return repo.findById(id).orElseThrow(
                () -> new NotFoundException(messageHelper.getMessage("reportApi.notFound", id)));
    }

    /** Đồng bộ tham số con theo nội dung: thêm mới cái chưa có, xóa mềm cái không còn. */
    private void syncParams(Long reportApiId, String contents, Integer type) {
        Set<String> parsed = parseParamCodes(contents, type);
        List<ReportApiParam> existing = paramRepository.findByReportApiIdAndStatusOrderByCodeAsc(reportApiId, 1);
        Set<String> existingCodes = existing.stream()
                .map(ReportApiParam::getCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));

        List<ReportApiParam> toInsert = parsed.stream()
                .filter(code -> !existingCodes.contains(code))
                .map(code -> ReportApiParam.builder()
                        .reportApiId(reportApiId)
                        .code(code)
                        .status(1)
                        .createdBy(CoreUtils.getUsername())
                        .createdAt(LocalDateTime.now(ZoneId.systemDefault()))
                        .build())
                .toList();

        List<ReportApiParam> toDisable = existing.stream()
                .filter(param -> !parsed.contains(param.getCode()))
                .toList();
        toDisable.forEach(param -> {
            param.setStatus(0);
            param.setUpdatedBy(CoreUtils.getUsername());
            param.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
        });

        paramRepository.saveAll(toInsert);
        paramRepository.saveAll(toDisable);
    }

    private void validateRequired(ReportApiDto dto) {
        if (ValidationUtils.isBlank(dto.getCode())) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.code.required"));
        }
        if (ValidationUtils.isBlank(dto.getName())) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.name.required"));
        }
        if (dto.getType() == null) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.type.required"));
        }
        if ((dto.getType() == TYPE_SQL || dto.getType() == TYPE_PROCEDURE)
                && dto.getReportConnectionId() == null) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.connectionRequired"));
        }
        if (dto.getType() != TYPE_JSON && ValidationUtils.isBlank(dto.getContents())) {
            throw new ValidationException(messageHelper.getMessage("reportApi.validation.contents.required"));
        }
    }
}
