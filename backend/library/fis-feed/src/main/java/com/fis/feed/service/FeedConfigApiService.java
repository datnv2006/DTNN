package com.fis.feed.service;

import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.data.util.JpaOrderUtils;
import com.fis.feed.config.FeedProperties;
import com.fis.feed.dto.FeedConfigDto;
import com.fis.feed.dto.FeedConfigFilterRequest;
import com.fis.feed.dto.FeedFieldDto;
import com.fis.feed.dto.FeedMetaRes;
import com.fis.feed.dto.SourceFieldsRes;
import com.fis.feed.entity.FeedConfig;
import com.fis.feed.entity.FeedField;
import com.fis.feed.model.FeedConfigException;
import com.fis.feed.model.FeedDefinition;
import com.fis.feed.model.FeedKind;
import com.fis.feed.repository.FeedConfigRepository;
import com.fis.feed.repository.FeedFieldRepository;
import com.fis.feed.schema.FeedSchemaGuard;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.ValidationException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Nghiệp vụ API cấu hình feed ({@code /feed-config}). Lỗi cấu hình ({@link FeedConfigException}) được dịch sang
 * {@link ValidationException} (400) bằng message key i18n; không có đường nào nhận SQL tự do.
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "feed.api", name = "enabled", havingValue = "true")
public class FeedConfigApiService {

    private static final List<String> COMMON_DOC_COLUMNS = List.of("DOC_NO", "DOC_DATE", "DIRECTION", "METHOD",
            "ORDER_NO", "CONTRACT_NO", "CONTRACT_SIGN_DATE", "DECISION_NO", "PLAN_NO", "VOUCHER_NO", "APPROVED_DATE",
            "APPROVAL_STATUS", "STATUS", "ORG_UNIT_ID", "NOTE", "CREATED_AT", "UPDATED_AT");

    static final int MIN_PAGE_SIZE = 1;
    static final int MAX_PAGE_SIZE = 200;

    private final FeedConfigRepository configRepository;
    private final FeedFieldRepository fieldRepository;
    private final FeedConfigValidator validator;
    private final FeedConfigCache cache;
    private final FeedService feedService;
    private final FeedSourceMetadata metadata;
    private final FeedSchemaGuard guard;
    private final MessageHelper messageHelper;
    private final FeedProperties properties;

    public FeedConfigApiService(FeedConfigRepository configRepository, FeedFieldRepository fieldRepository,
                                FeedConfigValidator validator, FeedConfigCache cache, FeedService feedService,
                                FeedSourceMetadata metadata, FeedSchemaGuard guard, MessageHelper messageHelper,
                                FeedProperties properties) {
        this.configRepository = configRepository;
        this.fieldRepository = fieldRepository;
        this.validator = validator;
        this.cache = cache;
        this.feedService = feedService;
        this.metadata = metadata;
        this.guard = guard;
        this.messageHelper = messageHelper;
        this.properties = properties;
    }

    /** Lan can FE lấy từ đây: bảng TABLE được phép, kết nối, tiền tố topic, tên cố định của bản tin. */
    public FeedMetaRes meta() {
        return new FeedMetaRes(guard.allowedTables(), properties.getAllowedConnections(), properties.getTopicPrefix(),
                FeedKind.RESERVED_NAMES.stream().sorted().toList(), com.fis.feed.model.FeedKeyStyle.STYLES,
                com.fis.feed.model.FeedKeyStyle.STYLES.stream().collect(java.util.stream.Collectors.toMap(
                        s -> s, com.fis.feed.model.FeedKeyStyle::reservedNames, (a, b) -> a, java.util.LinkedHashMap::new)));
    }

    @Transactional(readOnly = true)
    public PageableResponse<FeedConfigDto> search(SearchRequest<FeedConfigFilterRequest> request) {
        int page = 0;
        int size = 10;
        if (request.getPagination() != null) {
            page = Math.max(0, request.getPagination().getPage() - 1); // FE gửi page 1-based
            size = request.getPagination().getSize();
            if (size < MIN_PAGE_SIZE || size > MAX_PAGE_SIZE) {
                throw new ValidationException(messageHelper.getMessage("feedConfig.validation.size.invalid",
                        size, MIN_PAGE_SIZE, MAX_PAGE_SIZE));
            }
        }
        Sort sort = CollectionUtils.isEmpty(request.getSorts())
                ? Sort.by(Sort.Direction.ASC, "targetTable") : JpaOrderUtils.buildSort(request.getSorts());
        Pageable pageable = PageRequest.of(page, size, sort);
        Page<FeedConfig> result = configRepository.findAll(specification(request.getFilter()), pageable);
        List<FeedConfigDto> content = result.getContent().stream().map(c -> toDto(c, List.of())).toList();
        return PageableResponse.<FeedConfigDto>builder()
                .content(content)
                .pageNumber(result.getNumber())
                .pageSize(result.getSize())
                .totalPages(result.getTotalPages())
                .totalElements(result.getTotalElements())
                .numberOfElements(result.getNumberOfElements())
                .build();
    }

    @Transactional(readOnly = true)
    public FeedConfigDto get(Long id) {
        FeedConfig config = require(id);
        return toDto(config, fieldRepository.findByFeedConfigIdOrderBySortOrderAscIdAsc(id));
    }

    @Transactional
    public FeedConfigDto create(FeedConfigDto dto) {
        return translate(() -> {
            dto.setId(null);
            validator.validate(dto, null);
            FeedConfig config = new FeedConfig();
            apply(dto, config);
            config.setCreatedBy(CoreUtils.getUsername());
            config.setCreatedAt(now());
            FeedConfig saved = configRepository.save(config);
            List<FeedField> fields = saveFields(saved.getId(), dto.getFields());
            cache.refresh();
            return toDto(saved, fields);
        });
    }

    @Transactional
    public FeedConfigDto update(Long id, FeedConfigDto dto) {
        return translate(() -> {
            FeedConfig config = require(id);
            validator.validate(dto, id);
            apply(dto, config);
            config.setUpdatedBy(CoreUtils.getUsername());
            config.setUpdatedAt(now());
            FeedConfig saved = configRepository.save(config);
            fieldRepository.deleteByFeedConfigId(id); // thay cả bộ fields
            fieldRepository.flush();
            List<FeedField> fields = saveFields(id, dto.getFields());
            cache.refresh();
            return toDto(saved, fields);
        });
    }

    @Transactional
    public void delete(Long id) {
        require(id);
        fieldRepository.deleteByFeedConfigId(id);
        configRepository.deleteById(id);
        cache.refresh();
    }

    /** Ráp thử bản tin của một bản ghi — KHÔNG gửi. Cho phép cả cấu hình đang tắt. */
    @Transactional(readOnly = true)
    public com.fasterxml.jackson.databind.node.ObjectNode preview(Long id, String key) {
        return translate(() -> {
            require(id);
            FeedDefinition def = cache.load(id).orElseThrow(() -> new NotFoundException(notFound(id)));
            return feedService.preview(def, key);
        });
    }

    @Transactional(readOnly = true)
    public SourceFieldsRes sourceFields(String kind, String ref) {
        return translate(() -> {
            String k = kind == null ? "" : kind.trim().toUpperCase(Locale.ROOT);
            if (ref == null || ref.isBlank()) {
                throw new FeedConfigException("feedConfig.validation.sourceRef.required");
            }
            return switch (k) {
                case FeedKind.DOC -> docFields(ref.trim());
                case FeedKind.TABLE -> tableFields(ref.trim());
                case FeedKind.REPORT -> reportFields(ref.trim());
                default -> throw new FeedConfigException("feedConfig.validation.sourceKind.invalid", kind);
            };
        });
    }

    public void refreshCache() {
        cache.refresh();
    }

    private SourceFieldsRes docFields(String code) {
        if (!metadata.docTypeExists(code)) {
            throw new FeedConfigException("feedConfig.validation.docType.unknown", code);
        }
        List<SourceFieldsRes.Item> header = new ArrayList<>(items(metadata.docFields(code, null)));
        for (String col : COMMON_DOC_COLUMNS) {
            if (guard.hasColumn("DOC_HEADER", col) && header.stream().noneMatch(i -> i.ref().equalsIgnoreCase(col))) {
                header.add(new SourceFieldsRes.Item(col, col));
            }
        }
        List<SourceFieldsRes.Grid> grids = metadata.docGrids(code).stream()
                .map(g -> new SourceFieldsRes.Grid(g.ref(), g.label(), items(metadata.docFields(code, g.ref()))))
                .toList();
        return new SourceFieldsRes(header, grids);
    }

    /** L2: chỉ bảng trong allowlist, đã bỏ cột nhạy cảm (guard.columns). */
    private SourceFieldsRes tableFields(String table) {
        List<SourceFieldsRes.Item> cols = guard.columns(guard.feedTable(table)).keySet().stream()
                .map(c -> new SourceFieldsRes.Item(c, c)).toList();
        return new SourceFieldsRes(cols, List.of());
    }

    private SourceFieldsRes reportFields(String code) {
        if (!metadata.reportConfigExists(code)) {
            throw new FeedConfigException("feedConfig.validation.report.unknown", code);
        }
        List<SourceFieldsRes.Item> header = guard.columns("REPORT_INSTANCE").keySet().stream()
                .map(c -> new SourceFieldsRes.Item(c, c)).toList();
        List<SourceFieldsRes.Grid> rows = List.of(new SourceFieldsRes.Grid(FeedKind.REPORT_ROWS, FeedKind.REPORT_ROWS,
                items(metadata.reportAttrKeys(code))));
        return new SourceFieldsRes(header, rows);
    }

    private static List<SourceFieldsRes.Item> items(List<FeedSourceMetadata.Item> src) {
        return src.stream().map(i -> new SourceFieldsRes.Item(i.ref(), i.label())).toList();
    }

    private List<FeedField> saveFields(Long configId, List<FeedFieldDto> dtos) {
        List<FeedField> fields = new ArrayList<>();
        String user = CoreUtils.getUsername();
        for (FeedFieldDto d : dtos == null ? List.<FeedFieldDto>of() : dtos) {
            fields.add(FeedField.builder().feedConfigId(configId).gridKey(d.getGridKey()).sourceRef(d.getSourceRef())
                    .targetName(d.getTargetName()).targetSlot(d.getTargetSlot()).sortOrder(d.getSortOrder())
                    .createdBy(user).createdAt(now()).build());
        }
        return fieldRepository.saveAll(fields);
    }

    private FeedConfig require(Long id) {
        return configRepository.findById(id).orElseThrow(() -> new NotFoundException(notFound(id)));
    }

    private String notFound(Long id) {
        return messageHelper.getMessage("feedConfig.notFound", id);
    }

    private <T> T translate(Supplier<T> action) {
        try {
            return action.get();
        } catch (FeedConfigException ex) {
            throw new ValidationException(messageHelper.getMessage(ex.getMessageKey(), ex.getArgs()), ex);
        }
    }

    private static void apply(FeedConfigDto d, FeedConfig c) {
        c.setSourceKind(d.getSourceKind());
        c.setSourceRef(d.getSourceRef());
        c.setFilterColumn(d.getFilterColumn());
        c.setFilterValues(d.getFilterValues());
        c.setTargetTable(d.getTargetTable());
        c.setSourceCode(d.getSourceCode());
        c.setSchemaVersion(d.getSchemaVersion());
        c.setConnectionName(d.getConnectionName());
        c.setKeyStyle(d.getKeyStyle());
        c.setTopic(d.getTopic());
        c.setNote(d.getNote());
        c.setStatus(d.getStatus());
    }

    static FeedConfigDto toDto(FeedConfig c, List<FeedField> fields) {
        FeedConfigDto d = new FeedConfigDto();
        d.setId(c.getId());
        d.setSourceKind(c.getSourceKind());
        d.setSourceRef(c.getSourceRef());
        d.setFilterColumn(c.getFilterColumn());
        d.setFilterValues(c.getFilterValues());
        d.setTargetTable(c.getTargetTable());
        d.setSourceCode(c.getSourceCode());
        d.setSchemaVersion(c.getSchemaVersion());
        d.setConnectionName(c.getConnectionName());
        d.setKeyStyle(c.getKeyStyle());
        d.setTopic(c.getTopic());
        d.setNote(c.getNote());
        d.setStatus(c.getStatus());
        d.setCreatedBy(c.getCreatedBy());
        d.setCreatedAt(c.getCreatedAt());
        d.setUpdatedBy(c.getUpdatedBy());
        d.setUpdatedAt(c.getUpdatedAt());
        d.setFields(fields.stream().map(f -> new FeedFieldDto(f.getGridKey(), f.getSourceRef(), f.getTargetName(),
                f.getTargetSlot(), f.getSortOrder())).toList());
        return d;
    }

    static Specification<FeedConfig> specification(FeedConfigFilterRequest f) {
        if (f == null) {
            return Specification.unrestricted();
        }
        return (root, query, cb) -> {
            List<Predicate> ps = new ArrayList<>();
            if (f.getSourceKind() != null && !f.getSourceKind().isBlank()) {
                ps.add(cb.equal(root.get("sourceKind"), f.getSourceKind().trim().toUpperCase(Locale.ROOT)));
            }
            if (f.getStatus() != null) {
                ps.add(cb.equal(root.get("status"), f.getStatus()));
            }
            like(cb, root, ps, "sourceRef", f.getSourceRef());
            like(cb, root, ps, "targetTable", f.getTargetTable());
            like(cb, root, ps, "topic", f.getTopic());
            return cb.and(ps.toArray(new Predicate[0]));
        };
    }

    private static void like(jakarta.persistence.criteria.CriteriaBuilder cb,
                             jakarta.persistence.criteria.Root<FeedConfig> root, List<Predicate> ps, String attr,
                             String value) {
        if (value != null && !value.isBlank()) {
            // % và _ của người dùng không được thành ký tự đại diện: escape rồi so LIKE ... ESCAPE '\'
            String escaped = value.trim().toUpperCase(Locale.ROOT)
                    .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
            ps.add(cb.like(cb.upper(root.get(attr)), "%" + escaped + "%", '\\'));
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneId.systemDefault());
    }
}
