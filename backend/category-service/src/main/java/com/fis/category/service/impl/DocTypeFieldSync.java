package com.fis.category.service.impl;

import com.fis.category.dto.DocTypeFieldDto;
import com.fis.category.dto.DocTypeFieldParamDto;
import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.category.entity.DocTypeField;
import com.fis.category.entity.DocTypeFieldParam;
import com.fis.category.model.mapper.DocTypeFieldMapper;
import com.fis.category.model.mapper.DocTypeFieldParamMapper;
import com.fis.category.repository.DocFieldKeyRepository;
import com.fis.category.repository.DocTypeFieldParamRepository;
import com.fis.category.repository.DocTypeFieldRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.persistence.Tuple;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;

/**
 * Nạp/ghi tab "Trường trên form" ({@code DOC_TYPE_FIELD} + {@code DOC_TYPE_FIELD_PARAM}) của
 * một chứng từ — CẢ trường vùng đầu form ({@code GRID_KEY IS NULL}) LẪN cột của mọi lưới
 * ({@code GRID_KEY} = mã lưới), vì 2 khái niệm này cùng nằm vật lý trong một bảng
 * {@code DOC_TYPE_FIELD} theo DDL.
 *
 * <p>Bản nháp FE chỉ gửi tên khoá cho cột lưới ({@code grid.cols: string[]}, không kèm
 * label/widget riêng) — cột cùng {@code GRID_KEY + FIELD_KEY} giữ cấu hình và tham số đã lưu.
 * Cột mới được tạo với {@code WIDGET} suy tự động, {@code LABEL=NULL}
 * (FE/BE đọc dùng {@code DOC_FIELD_KEY.LABEL_VI} khi hiển thị),
 * {@code SECTION_CODE} lấy từ khối {@code KIND=GRID} đang trỏ tới lưới đó.
 *
 * <p>Đơn giản hoá CÓ CHỦ Ý so với các Sync 1 bảng khác: vì {@code fields} (đầu form) và
 * {@code grids[].cols} (cột lưới) cùng ghi vào MỘT bảng, {@code replace()} chỉ giữ nguyên dữ
 * liệu cũ khi CẢ HAI tham số đều {@code null}; nếu một trong hai khác {@code null} thì thay
 * TOÀN BỘ bảng (vế còn lại coi là rỗng) — khớp đúng thực tế FE luôn gửi cả draft một lần, không
 * có luồng PATCH riêng từng phần.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeFieldSync {

    private final DocTypeFieldRepository fieldRepo;
    private final DocTypeFieldParamRepository paramRepo;
    private final DocTypeFieldMapper fieldMapper;
    private final DocTypeFieldParamMapper paramMapper;
    private final DocFieldKeyRepository docFieldKeyRepo;
    private final MessageHelper messageHelper;

    /**
     * Cache từ điển trường DOC_FIELD_KEY — bảng này gần như tĩnh (chỉ đổi khi admin
     * thêm/sửa/xoá trường). Nạp 1 lần, tránh query SELECT * FROM DOC_FIELD_KEY
     * mỗi khi xem chi tiết biểu mẫu.
     */
    private final AtomicReference<Map<String, DocFieldKey>> fieldKeyLookupCache = new AtomicReference<>();

    /** Lấy lookup map, nạp lần đầu nếu chưa có. Thread-safe nhờ AtomicReference + immutable map. */
    private Map<String, DocFieldKey> getFieldKeyLookup() {
        Map<String, DocFieldKey> local = fieldKeyLookupCache.get();
        if (local != null) {
            return local;
        }
        synchronized (this) {
            local = fieldKeyLookupCache.get();
            if (local != null) {
                return local;
            }
            log.info("Nạp cache DOC_FIELD_KEY lần đầu");
            local = docFieldKeyRepo.findAll().stream()
                    .filter(k -> k.getFieldKey() != null)
                    .collect(Collectors.toMap(k -> k.getFieldKey().toUpperCase(), k -> k, (a, b) -> a));
            fieldKeyLookupCache.set(local);
            return local;
        }
    }

    /** Gọi khi DOC_FIELD_KEY bị thêm/sửa/xoá để cache tự nạp lại lần sau. */
    public void evictFieldKeyCache() {
        fieldKeyLookupCache.set(null);
        log.info("Đã xoá cache DOC_FIELD_KEY");
    }

    /** Khoá ghép cho cột lưới trong map trả về của {@link #replace}. */
    public static String gridColKey(String gridKey, String fieldKey) {
        return gridKey + "::" + fieldKey;
    }

    /** Toàn bộ dòng DOC_TYPE_FIELD của 1 chứng từ (cả đầu form lẫn cột lưới), CHƯA lọc theo grid. */
    public List<DocTypeField> findAllRaw(Long docTypeId) {
        return fieldRepo.findByDocTypeIdOrderByGridKeyAscSortOrderAsc(docTypeId);
    }

    public List<Long> findExistingFieldIds(Long docTypeId) {
        return findAllRaw(docTypeId).stream().map(DocTypeField::getDocTypeFieldId).toList();
    }

    /** Tab "Trường trên form": chỉ trường vùng đầu form, kèm tham số + dataType đọc từ Từ điển trường. */
    public List<DocTypeFieldDto> loadHeaderFields(Long docTypeId) {
        return loadHeaderFields(findAllRaw(docTypeId));
    }

    public List<DocTypeFieldDto> loadHeaderFields(List<DocTypeField> all) {
        List<DocTypeField> header = all.stream().filter(f -> f.getGridKey() == null).toList();
        return enrich(header);
    }

    /** Cột của từng lưới, nhóm theo GRID_KEY, theo đúng thứ tự SORT_ORDER — dùng để ghép vào DocTypeGridDto.cols. */
    public Map<String, List<String>> loadGridColsByGridKey(Long docTypeId) {
        return loadGridColsByGridKey(findAllRaw(docTypeId));
    }

    public Map<String, List<String>> loadGridColsByGridKey(List<DocTypeField> all) {
        return all.stream()
                .filter(f -> f.getGridKey() != null)
                .collect(Collectors.groupingBy(DocTypeField::getGridKey, LinkedHashMap::new,
                        Collectors.mapping(DocTypeField::getFieldKey, Collectors.toList())));
    }

    /** {@code LEAD_ROW_FROM} khác rỗng của cột lưới, nhóm theo GRID_KEY rồi FIELD_KEY — ghép vào DocTypeGridDto.colLeadRowFrom. */
    public Map<String, Map<String, String>> loadGridColLeadRowFrom(List<DocTypeField> all) {
        Map<String, Map<String, String>> result = new LinkedHashMap<>();
        for (DocTypeField f : all) {
            if (f.getGridKey() != null && !ValidationUtils.isNullOrEmpty(f.getLeadRowFrom())) {
                result.computeIfAbsent(f.getGridKey(), k -> new LinkedHashMap<>()).put(f.getFieldKey(), f.getLeadRowFrom());
            }
        }
        return result;
    }

    /**
     * Toàn bộ field (đầu form + cột lưới) kèm sẵn tham số, gộp DOC_TYPE_FIELD +
     * DOC_TYPE_FIELD_PARAM thành 1 round trip (LEFT JOIN) thay vì 2 — dùng cho
     * {@code loadFullConfig} thay cho {@link #findAllRaw} + query param riêng trong
     * {@link #enrich(List)}.
     */
    public FieldsWithParams loadAllWithParams(Long docTypeId) {
        List<Tuple> rows = fieldRepo.findWithParamsByDocTypeId(docTypeId);

        Map<Long, DocTypeField> fieldsById = new LinkedHashMap<>();
        Map<Long, List<DocTypeFieldParamDto>> paramsByField = new LinkedHashMap<>();
        for (Tuple row : rows) {
            DocTypeField field = row.get("field", DocTypeField.class);
            fieldsById.putIfAbsent(field.getDocTypeFieldId(), field);

            Long paramId = row.get("paramId", Long.class);
            if (paramId != null) {
                paramsByField.computeIfAbsent(field.getDocTypeFieldId(), k -> new ArrayList<>())
                        .add(DocTypeFieldParamDto.builder()
                                .docTypeFieldParamId(paramId)
                                .paramName(row.get("paramName", String.class))
                                .fromFieldKey(row.get("fromFieldKey", String.class))
                                .fixedValue(row.get("fixedValue", String.class))
                                .sortOrder(row.get("paramSortOrder", Integer.class))
                                .build());
            }
        }

        return new FieldsWithParams(List.copyOf(fieldsById.values()), paramsByField);
    }

    /** Kết quả của {@link #loadAllWithParams}: field cha + tham số con đã gộp sẵn theo id field. */
    public record FieldsWithParams(List<DocTypeField> allFields, Map<Long, List<DocTypeFieldParamDto>> paramsByFieldId) {
    }

    /** Biến thể của {@link #loadHeaderFields(List)} dùng tham số đã nạp sẵn (từ {@link #loadAllWithParams}) thay vì query lại. */
    public List<DocTypeFieldDto> loadHeaderFields(List<DocTypeField> all, Map<Long, List<DocTypeFieldParamDto>> paramsByFieldId) {
        List<DocTypeField> header = all.stream().filter(f -> f.getGridKey() == null).toList();
        return enrich(header, paramsByFieldId);
    }

    private List<DocTypeFieldDto> enrich(List<DocTypeField> fields) {
        if (fields.isEmpty()) {
            return List.of();
        }
        List<Long> ids = fields.stream().map(DocTypeField::getDocTypeFieldId).toList();
        Map<Long, List<DocTypeFieldParamDto>> paramsByField =
                paramRepo.findByDocTypeFieldIdInOrderByDocTypeFieldIdAscSortOrderAsc(ids).stream()
                        .collect(Collectors.groupingBy(DocTypeFieldParam::getDocTypeFieldId,
                                Collectors.collectingAndThen(Collectors.toList(), paramMapper::toDtos)));
        return enrich(fields, paramsByField);
    }

    private List<DocTypeFieldDto> enrich(List<DocTypeField> fields, Map<Long, List<DocTypeFieldParamDto>> paramsByField) {
        if (fields.isEmpty()) {
            return List.of();
        }

        // Nạp từ cache từ điển trường (chỉ query DB 1 lần, không nạp lại mỗi lần xem chi tiết)
        Map<String, DocFieldKey> byKey = getFieldKeyLookup();

        return fields.stream().map(f -> {
            DocTypeFieldDto dto = fieldMapper.toDto(f);
            dto.setParams(paramsByField.getOrDefault(f.getDocTypeFieldId(), List.of()));
            String k = f.getFieldKey() != null ? f.getFieldKey().toUpperCase() : "";
            DocFieldKey fk = byKey.get(k);
            if (fk != null) {
                dto.setDataType(fk.getDataType());
            }
            return dto;
        }).toList();
    }

    /**
     * Thay toàn bộ DOC_TYPE_FIELD (đầu form + cột lưới) bằng dữ liệu mới. Trả về
     * {@code Map<khoá ghép, docTypeFieldId>} — khoá đầu form là chính {@code FIELD_KEY}, khoá
     * cột lưới là {@code gridKey::fieldKey} (xem {@link #gridColKey}) — để
     * {@code DocFieldRuleSync} tra ngược ID thật khi ghi luật.
     */
    public Map<String, Long> replace(Long docTypeId, List<DocTypeFieldDto> headerFields,
            List<DocTypeGridDto> gridsWithCols, Map<String, String> sectionCodeByGridKey) {
        return replace(docTypeId, headerFields, gridsWithCols, sectionCodeByGridKey, null);
    }

    /** Nhân bản dùng snapshot của NGUỒN để không tái dựng cột lưới từ mặc định hoặc dữ liệu đích. */
    public Map<String, Long> replace(Long docTypeId, List<DocTypeFieldDto> headerFields,
            List<DocTypeGridDto> gridsWithCols, Map<String, String> sectionCodeByGridKey, FieldsWithParams copySource) {

        if (headerFields == null && gridsWithCols == null) {
            return findAllRaw(docTypeId).stream().collect(Collectors.toMap(
                    f -> f.getGridKey() == null ? f.getFieldKey() : gridColKey(f.getGridKey(), f.getFieldKey()),
                    DocTypeField::getDocTypeFieldId, (a, b) -> a));
        }

        List<DocTypeField> existing = findAllRaw(docTypeId);
        Map<String, GridColumnConfig> existingColumns = copySource == null ? loadGridColumnConfigs(existing)
                : gridColumnConfigs(copySource.allFields(), copySource.paramsByFieldId());

        List<DocTypeFieldDto> headers = headerFields == null ? List.of() : headerFields;
        List<DocTypeGridDto> grids = gridsWithCols == null ? List.of() : gridsWithCols;
        Map<String, String> sectionByGrid = sectionCodeByGridKey == null ? Map.of() : sectionCodeByGridKey;

        validateNoDuplicateHeaderKey(headers);

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());

        FieldRows pending = new FieldRows(existingColumns,
                headerClearOnClone(copySource == null ? existing : copySource.allFields()));
        AuditStamp audit = new AuditStamp(username, now);
        addHeaderRows(docTypeId, headers, audit, pending);
        addGridRows(docTypeId, grids, sectionByGrid, audit, pending);
        retainGridReferences(pending);

        List<Long> oldIds = existing.stream().map(DocTypeField::getDocTypeFieldId).toList();
        if (!oldIds.isEmpty()) {
            paramRepo.deleteByDocTypeFieldIdIn(oldIds);
        }
        fieldRepo.deleteByDocTypeId(docTypeId);
        // Flush delete trước saveAll để không vướng unique key khi field được giữ nguyên lúc sửa.
        fieldRepo.flush();

        List<DocTypeField> saved = fieldRepo.saveAll(pending.rows);

        List<DocTypeFieldParam> allParams = new ArrayList<>();
        Map<String, Long> result = new LinkedHashMap<>();
        for (int i = 0; i < saved.size(); i++) {
            DocTypeField savedField = saved.get(i);
            result.put(pending.returnKeys.get(i), savedField.getDocTypeFieldId());

            allParams.addAll(buildFieldParams(savedField.getDocTypeFieldId(), pending.params.get(i), username, now));
        }
        if (!allParams.isEmpty()) {
            paramRepo.saveAll(allParams);
        }

        log.info("Ghi trường của chứng từ {} - đầu form: {}, cột lưới: {}", docTypeId, headers.size(),
                saved.size() - headers.size());
        return result;
    }

    private record AuditStamp(String username, LocalDateTime now) { }

    private record GridColumnConfig(DocTypeField field, List<DocTypeFieldParamDto> params) { }

    private static final class FieldRows {
        private final List<DocTypeField> rows = new ArrayList<>();
        private final List<List<DocTypeFieldParamDto>> params = new ArrayList<>();
        private final List<String> returnKeys = new ArrayList<>();
        private final Map<String, GridColumnConfig> existingColumns;
        /** CLEAR_ON_CLONE đang lưu của trường đầu form — bảng bị xoá rồi ghi lại nên phải mang sang. */
        private final Map<String, Integer> headerClearOnClone;

        private FieldRows(Map<String, GridColumnConfig> existingColumns, Map<String, Integer> headerClearOnClone) {
            this.existingColumns = existingColumns;
            this.headerClearOnClone = headerClearOnClone;
        }
    }

    private static Map<String, Integer> headerClearOnClone(List<DocTypeField> existing) {
        Map<String, Integer> result = new HashMap<>();
        for (DocTypeField f : existing) {
            if (f.getGridKey() == null && f.getClearOnClone() != null) {
                result.put(f.getFieldKey(), f.getClearOnClone());
            }
        }
        return result;
    }

    private void addHeaderRows(Long docTypeId, List<DocTypeFieldDto> headers, AuditStamp audit, FieldRows pending) {
        int order = 1;
        for (DocTypeFieldDto dto : headers) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getFieldKey())) {
                continue;
            }
            DocFieldKey fk = requireActiveFieldKey(dto.getFieldKey());
            String effectiveSourceKind = !ValidationUtils.isNullOrEmpty(dto.getSourceKind())
                    ? dto.getSourceKind() : fk.getSourceKind();

            DocTypeField header = buildHeader(docTypeId, dto, fk, effectiveSourceKind, order++, audit);
            header.setClearOnClone(dto.getClearOnClone() != null ? dto.getClearOnClone()
                    : pending.headerClearOnClone.getOrDefault(fk.getFieldKey(), 0));
            pending.rows.add(header);
            pending.params.add(supportsParams(effectiveSourceKind) ? dto.getParams() : null);
            pending.returnKeys.add(fk.getFieldKey());
        }
    }

    private DocTypeField buildHeader(Long docTypeId, DocTypeFieldDto dto, DocFieldKey fk,
            String effectiveSourceKind, int order, AuditStamp audit) {
        if (!ValidationUtils.isNullOrEmpty(dto.getSourceKind())
                && !dto.getSourceKind().equalsIgnoreCase(String.valueOf(fk.getSourceKind()))
                && ValidationUtils.isNullOrEmpty(dto.getSourceRef())) {
            throw new ValidationException(messageHelper.getMessage("docType.field.validation.sourceRefRequired", dto.getFieldKey()));
        }
        return DocTypeField.builder()
                .docTypeId(docTypeId)
                .fieldKey(fk.getFieldKey())
                .gridKey(null)
                .sectionCode(dto.getSectionCode())
                .sortOrder(order)
                .colSpan(dto.getColSpan() != null ? dto.getColSpan() : 1)
                .label(dto.getLabel())
                .placeholder(dto.getPlaceholder())
                .widget(!ValidationUtils.isNullOrEmpty(dto.getWidget()) ? dto.getWidget() : autoWidget(fk, effectiveSourceKind))
                .sourceKind(dto.getSourceKind())
                .sourceRef(dto.getSourceRef())
                .dependsOn(dto.getDependsOn())
                .clearOnParentChange(dto.getClearOnParentChange() != null ? dto.getClearOnParentChange() : 1)
                .visibleWhen(dto.getVisibleWhen())
                .readonlyWhen(dto.getReadonlyWhen())
                .leadRowFrom(trimToNull(dto.getLeadRowFrom()))
                .defaultExpr(dto.getDefaultExpr())
                .linkType(ValidationUtils.isNullOrEmpty(dto.getLinkType()) || dto.getLinkType().isBlank() ? null : dto.getLinkType().trim())
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(audit.username()).createdAt(audit.now()).updatedBy(audit.username()).updatedAt(audit.now())
                .build();
    }

    private void addGridRows(Long docTypeId, List<DocTypeGridDto> grids, Map<String, String> sectionByGrid,
            AuditStamp audit, FieldRows pending) {
        for (DocTypeGridDto grid : grids) {
            if (grid == null || ValidationUtils.isNullOrEmpty(grid.getGridKey()) || CollectionUtils.isEmpty(grid.getCols())) {
                continue;
            }
            addGridColumns(docTypeId, grid, sectionByGrid, audit, pending);
        }
    }

    private void addGridColumns(Long docTypeId, DocTypeGridDto grid, Map<String, String> sectionByGrid,
            AuditStamp audit, FieldRows pending) {
        String gridKey = grid.getGridKey().trim();
        String sectionCode = sectionByGrid.get(gridKey);
        Set<String> seenInGrid = new HashSet<>();
        int colOrder = 1;
        for (String rawKey : grid.getCols()) {
            if (ValidationUtils.isNullOrEmpty(rawKey)) {
                continue;
            }
            DocFieldKey fk = requireActiveFieldKey(rawKey);
            if (!seenInGrid.add(fk.getFieldKey())) {
                throw new ValidationException(messageHelper.getMessage(
                        "docType.field.validation.duplicateGridColumn", gridKey, fk.getFieldKey()));
            }
            DocTypeField column = DocTypeField.builder()
                    .docTypeId(docTypeId)
                    .fieldKey(fk.getFieldKey())
                    .gridKey(gridKey)
                    .sectionCode(sectionCode)
                    .sortOrder(colOrder++)
                    .colSpan(1)
                    .label(null)
                    .widget(autoWidget(fk, fk.getSourceKind()))
                    .clearOnParentChange(1)
                    .status(1)
                    .createdBy(audit.username()).createdAt(audit.now()).updatedBy(audit.username()).updatedAt(audit.now())
                    .build();
            GridColumnConfig existing = pending.existingColumns.get(gridColKey(gridKey, fk.getFieldKey()));
            if (existing != null) {
                copyGridColumnConfig(existing.field(), column);
            }
            if (grid.getColLeadRowFrom() != null) {
                column.setLeadRowFrom(trimToNull(valueIgnoreCase(grid.getColLeadRowFrom(), fk.getFieldKey())));
            }
            pending.rows.add(column);
            pending.params.add(existing == null ? null : existing.params());
            pending.returnKeys.add(gridColKey(gridKey, fk.getFieldKey()));
        }
    }

    /** Đọc cả cấu hình và params trước khi xóa; chỉ cột đúng lưới mới được kế thừa. */
    private Map<String, GridColumnConfig> loadGridColumnConfigs(List<DocTypeField> existing) {
        List<DocTypeField> columns = existing.stream().filter(f -> f.getGridKey() != null).toList();
        if (columns.isEmpty()) {
            return Map.of();
        }
        List<Long> ids = columns.stream().map(DocTypeField::getDocTypeFieldId).toList();
        Map<Long, List<DocTypeFieldParamDto>> paramsByField = new HashMap<>();
        for (DocTypeFieldParam param : paramRepo.findByDocTypeFieldIdInOrderByDocTypeFieldIdAscSortOrderAsc(ids)) {
            paramsByField.computeIfAbsent(param.getDocTypeFieldId(), id -> new ArrayList<>())
                    .add(DocTypeFieldParamDto.builder()
                            .paramName(param.getParamName()).fromFieldKey(param.getFromFieldKey())
                            .fixedValue(param.getFixedValue()).sortOrder(param.getSortOrder()).build());
        }
        return gridColumnConfigs(columns, paramsByField);
    }

    private Map<String, GridColumnConfig> gridColumnConfigs(List<DocTypeField> fields,
            Map<Long, List<DocTypeFieldParamDto>> paramsByField) {
        Map<String, GridColumnConfig> result = new HashMap<>();
        for (DocTypeField column : fields) {
            if (column.getGridKey() == null) continue;
            result.put(gridColKey(column.getGridKey(), column.getFieldKey()),
                    new GridColumnConfig(column, paramsByField.getOrDefault(column.getDocTypeFieldId(), List.of())));
        }
        return result;
    }

    private void copyGridColumnConfig(DocTypeField old, DocTypeField column) {
        column.setLabel(old.getLabel());
        column.setPlaceholder(old.getPlaceholder());
        column.setWidget(old.getWidget());
        column.setColSpan(old.getColSpan());
        column.setSourceKind(old.getSourceKind());
        column.setSourceRef(old.getSourceRef());
        column.setDependsOn(old.getDependsOn());
        column.setClearOnParentChange(old.getClearOnParentChange());
        column.setClearOnClone(old.getClearOnClone() != null ? old.getClearOnClone() : 0);
        column.setVisibleWhen(old.getVisibleWhen());
        column.setReadonlyWhen(old.getReadonlyWhen());
        column.setDefaultExpr(old.getDefaultExpr());
        column.setLeadRowFrom(old.getLeadRowFrom());
        column.setStatus(old.getStatus());
    }

    private static String valueIgnoreCase(Map<String, String> map, String key) {
        if (map.containsKey(key)) {
            return map.get(key);
        }
        return map.entrySet().stream().filter(e -> e.getKey() != null && e.getKey().trim().equalsIgnoreCase(key))
                .map(Map.Entry::getValue).findFirst().orElse(null);
    }

    /** Bỏ từng tham chiếu tới trường đã loại khỏi bản nháp; ngữ cảnh và params cố định vẫn giữ. */
    private void retainGridReferences(FieldRows pending) {
        Set<String> own = pending.rows.stream().map(f -> f.getFieldKey().trim().toUpperCase())
                .collect(Collectors.toSet());
        for (int i = 0; i < pending.rows.size(); i++) {
            DocTypeField column = pending.rows.get(i);
            if (column.getGridKey() == null) {
                continue;
            }
            column.setDependsOn(retainDependencies(column.getDependsOn(), own));
            List<DocTypeFieldParamDto> params = pending.params.get(i);
            if (params != null) {
                pending.params.set(i, params.stream()
                        .filter(p -> ValidationUtils.isNullOrEmpty(p.getFromFieldKey())
                                || DocTypeConfigValidator.isDependencyReference(own, p.getFromFieldKey()))
                        .toList());
            }
        }
    }

    private String retainDependencies(String dependsOn, Set<String> own) {
        if (dependsOn == null) {
            return null;
        }
        List<String> retained = new ArrayList<>();
        boolean removed = false;
        for (String parent : dependsOn.split(",")) {
            String ref = parent.trim();
            if (ref.isEmpty()) {
                continue;
            }
            if (DocTypeConfigValidator.isDependencyReference(own, ref)) {
                retained.add(ref);
            } else {
                removed = true;
            }
        }
        if (!removed) {
            return dependsOn;
        }
        return retained.isEmpty() ? null : String.join(",", retained);
    }

    private List<DocTypeFieldParam> buildFieldParams(Long fieldId, List<DocTypeFieldParamDto> params,
            String username, LocalDateTime now) {
        if (CollectionUtils.isEmpty(params)) {
            return List.of();
        }
        List<DocTypeFieldParam> rows = new ArrayList<>();
        int order2 = 1;
        for (DocTypeFieldParamDto p : params) {
            if (p == null || ValidationUtils.isNullOrEmpty(p.getParamName())) {
                continue;
            }
            if (ValidationUtils.isNullOrEmpty(p.getFromFieldKey()) == ValidationUtils.isNullOrEmpty(p.getFixedValue())) {
                throw new ValidationException(messageHelper.getMessage(
                        "docType.field.validation.paramSourceRequired", p.getParamName()));
            }
            rows.add(DocTypeFieldParam.builder()
                    .docTypeFieldId(fieldId)
                    .paramName(p.getParamName().trim())
                    .fromFieldKey(p.getFromFieldKey())
                    .fixedValue(p.getFixedValue())
                    .sortOrder(order2++)
                    .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                    .build());
        }
        return rows;
    }

    public void deleteAllOf(Long docTypeId) {
        List<Long> ids = findExistingFieldIds(docTypeId);
        if (!ids.isEmpty()) {
            paramRepo.deleteByDocTypeFieldIdIn(ids);
        }
        fieldRepo.deleteByDocTypeId(docTypeId);
    }

    private DocFieldKey requireActiveFieldKey(String rawKey) {
        DocFieldKey fk = docFieldKeyRepo.findByFieldKey(rawKey.trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docType.field.validation.fieldKeyNotFound", rawKey)));
        if (!Integer.valueOf(1).equals(fk.getStatus())) {
            throw new ValidationException(
                    messageHelper.getMessage("docType.field.validation.fieldKeyInactive", rawKey));
        }
        return fk;
    }

    /** API và SQL đều nhận named parameter được ánh xạ từ trường khác hoặc giá trị cố định. */
    private boolean supportsParams(String sourceKind) {
        return "API".equalsIgnoreCase(sourceKind) || "SQL".equalsIgnoreCase(sourceKind);
    }

    /** Khớp autoWidget() của chung-tu-tabs.js: DATE→DATE, NUMBER→NUMBER, có nguồn chọn→SELECT, còn lại→INPUT. */
    private String autoWidget(DocFieldKey fk, String effectiveSourceKind) {
        if ("DATE".equals(fk.getDataType())) {
            return "DATE";
        }
        if ("NUMBER".equals(fk.getDataType())) {
            return "NUMBER";
        }
        if (!ValidationUtils.isNullOrEmpty(effectiveSourceKind)) {
            return "SELECT";
        }
        return "INPUT";
    }

    private void validateNoDuplicateHeaderKey(List<DocTypeFieldDto> headers) {
        Set<String> seen = new HashSet<>();
        for (DocTypeFieldDto dto : headers) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getFieldKey())) {
                continue;
            }
            String key = dto.getFieldKey().trim().toUpperCase();
            if (!seen.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.field.validation.duplicateHeaderKey", dto.getFieldKey()));
            }
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
