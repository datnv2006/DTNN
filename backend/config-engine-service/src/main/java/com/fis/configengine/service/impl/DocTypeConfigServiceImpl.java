package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTemplateFieldConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocFieldRule;
import com.fis.configengine.entity.DocTemplateField;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.entity.DocTypeSection;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocFieldRuleRepository;
import com.fis.configengine.repository.DocTemplateFieldRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.DocTypeSectionRepository;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.GridSectionResolver;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** Gom cấu hình loại chứng từ từ 6 bảng . */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocTypeConfigServiceImpl implements DocTypeConfigService {

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocTypeGridRepository docTypeGridRepository;
    private final DocFieldRuleRepository docFieldRuleRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocTemplateFieldRepository docTemplateFieldRepository;
    private final DocTypeSectionRepository docTypeSectionRepository;
    private final MessageHelper messageHelper;

    /**
     * Dữ liệu cấu hình đã đọc của một loại chứng từ (7 câu). Một lần lưu chứng từ hỏi {@link #fetch} hơn chục lần (kiểm
     * hình dạng, quyền, luật, ô tự động, chất lượng…) ⇒ đệm theo REQUEST HTTP; DTO vẫn dựng MỚI mỗi lần (người gọi được sửa
     * DTO của mình, vd bỏ luật MIN ngày). Ngoài request (Kafka, lịch chạy) đọc thẳng như cũ. Cấu hình chỉ sửa ở
     * category-service ⇒ không đổi trong một request. Tắt: {@code config-engine.request-config-cache=false}.
     */
    private record Raw(DocType docType, List<DocTypeField> allFields, List<DocTypeGrid> grids,
                       Map<String, DocFieldKey> fieldKeyDict, List<DocFieldRule> rules, List<DocTypeSection> sections,
                       List<DocTemplateField> templateFields) {
    }

    private static final String RAW_ATTR = DocTypeConfigServiceImpl.class.getName() + ".raw";
    private static final Object RAW_ATTR_LOCK = new Object();

    @org.springframework.beans.factory.annotation.Value("${config-engine.request-config-cache:true}")
    private boolean requestCache = true;

    void setRequestCache(boolean requestCache) {
        this.requestCache = requestCache;
    }

    @SuppressWarnings("unchecked")
    private Raw requestCached(String docTypeCode) {
        org.springframework.web.context.request.RequestAttributes request = requestCache
                ? org.springframework.web.context.request.RequestContextHolder.getRequestAttributes() : null;
        if (request == null) {
            return load(docTypeCode);
        }
        Map<String, Raw> cache;
        synchronized (RAW_ATTR_LOCK) {
            cache = (Map<String, Raw>) request.getAttribute(RAW_ATTR,
                    org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            if (cache == null) {
                cache = new java.util.concurrent.ConcurrentHashMap<>();
                request.setAttribute(RAW_ATTR, cache, org.springframework.web.context.request.RequestAttributes.SCOPE_REQUEST);
            }
        }
        String key = docTypeCode.toUpperCase(Locale.ROOT);
        Raw raw = cache.get(key);
        if (raw == null) {
            raw = load(docTypeCode);
            cache.putIfAbsent(key, raw);
        }
        return raw;
    }

    private Raw load(String docTypeCode) {
        DocType docType = docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("businessMinutes.docType.notFound", docTypeCode)));

        // Dòng cấu hình STATUS=0 là đã tắt ở màn cấu hình — không áp dụng khi kiểm tra và sinh văn bản.
        List<DocTypeField> allFields = docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(f -> AppConstants.Status.isActive(f.getStatus()))
                .toList();
        List<DocTypeGrid> grids = docTypeGridRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(g -> AppConstants.Status.isActive(g.getStatus()))
                .toList();

        Set<String> fieldKeys = allFields.stream().map(DocTypeField::getFieldKey).collect(Collectors.toSet());
        Map<String, DocFieldKey> fieldKeyDict = Map.copyOf(docFieldKeyRepository.findByFieldKeyIn(fieldKeys).stream()
                .collect(Collectors.toMap(DocFieldKey::getFieldKey, f -> f, (a, b) -> a)));

        List<Long> fieldIds = allFields.stream().map(DocTypeField::getDocTypeFieldId).toList();
        List<DocFieldRule> rules = fieldIds.isEmpty()
                ? List.of() : List.copyOf(docFieldRuleRepository.findByDocTypeFieldIdIn(fieldIds));
        List<DocTypeSection> sections = docTypeSectionRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(s -> AppConstants.Status.isActive(s.getStatus()))
                .toList();
        List<DocTemplateField> templateFields = List.copyOf(docTemplateFieldRepository.findByDocTypeId(docType.getDocTypeId()));
        return new Raw(docType, allFields, grids, fieldKeyDict, rules, sections, templateFields);
    }

    @Override
    @Transactional(readOnly = true)
    public DocTypeConfigDto fetch(String docTypeCode) {
        if (ValidationUtils.isBlank(docTypeCode)) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }

        Raw raw = requestCached(docTypeCode);
        DocType docType = raw.docType();
        List<DocTypeField> allFields = raw.allFields();
        List<DocTypeGrid> grids = raw.grids();
        Map<String, DocFieldKey> fieldKeyDict = raw.fieldKeyDict();
        Map<Long, String> fieldKeyByFieldId = allFields.stream()
                .collect(Collectors.toMap(DocTypeField::getDocTypeFieldId, DocTypeField::getFieldKey));
        List<DocFieldRule> rules = raw.rules();

        DocTypeConfigDto dto = new DocTypeConfigDto();
        dto.setCode(docType.getCode());
        dto.setName(docType.getName());
        dto.setRequireApproval(docType.getRequireApproval());
        dto.setExtSignEndpoint(docType.getExtSignEndpoint());
        dto.setStockEffect(docType.getStockEffect());
        dto.setTemplatePath(docType.getTemplatePath());
        dto.setTemplateEngine(docType.getTemplateEngine());
        dto.setOutputFormat(docType.getOutputFormat());
        dto.setDocGroup(docType.getDocGroup());

        dto.setFields(allFields.stream()
                .filter(f -> f.getGridKey() == null)
                .map(this::toFieldDto)
                .toList());

        Map<String, String> gridVisibleWhen = gridVisibleWhenByKey(raw.sections(), grids);
        dto.setGrids(grids.stream()
                .map(g -> toGridDto(g, allFields, gridVisibleWhen.get(g.getGridKey().trim().toUpperCase(Locale.ROOT))))
                .toList());

        // Luật gắn với 1 dòng DOC_TYPE_FIELD ⇒ biết luôn lưới của cột (null = trường đầu form)
        Map<Long, DocTypeField> fieldById = new HashMap<>();
        allFields.forEach(f -> fieldById.put(f.getDocTypeFieldId(), f));
        dto.setRules(rules.stream()
                .filter(r -> AppConstants.Status.isActive(r.getStatus()))
                .map(r -> {
                    DocFieldRuleConfigDto rule = toRuleDto(r, fieldKeyByFieldId.get(r.getDocTypeFieldId()));
                    DocTypeField field = fieldById.get(r.getDocTypeFieldId());
                    rule.setGridKey(field != null ? field.getGridKey() : null);
                    return rule;
                })
                .toList());

        List<DocTemplateField> templateFields = raw.templateFields();
        dto.setTemplateFields(templateFields.stream()
                .filter(t -> AppConstants.Status.isActive(t.getStatus()))
                .sorted(Comparator.comparing(DocTemplateField::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(this::toTemplateFieldDto)
                .toList());

        dto.setDataTypeByFieldKey(fieldKeyDict.entrySet().stream()
                .collect(Collectors.toMap(Map.Entry::getKey, e -> e.getValue().getDataType())));

        dto.setLabelByFieldKey(labelByFieldKey(allFields, fieldKeyDict));

        Map<String, String> gridNameByKey = new HashMap<>();
        grids.stream()
                .filter(g -> !ValidationUtils.isBlank(g.getName()))
                .forEach(g -> gridNameByKey.putIfAbsent(g.getGridKey(), g.getName()));
        dto.setGridNameByKey(gridNameByKey);

        return dto;
    }

    /** Điều kiện hiện của lưới = VISIBLE_WHEN của khối chứa nó VÀ của chính lưới ({@link GridSectionResolver}); khoá viết hoa. */
    private Map<String, String> gridVisibleWhenByKey(List<DocTypeSection> sections, List<DocTypeGrid> grids) {
        Map<String, DocTypeSection> sectionByGrid = GridSectionResolver.sectionByGridKey(grids, sections);
        Map<String, String> gridVisibleWhen = new HashMap<>();
        for (DocTypeGrid g : grids) {
            String gridKey = GridSectionResolver.upper(g.getGridKey());
            String expr = GridSectionResolver.visibleWhen(sectionByGrid.get(gridKey), g);
            if (expr != null) {
                gridVisibleWhen.put(gridKey, expr);
            }
        }
        return gridVisibleWhen;
    }

    /** Nhãn trường: LABEL của loại chứng từ, không có thì LABEL_VI của DOC_FIELD_KEY. */
    private static Map<String, String> labelByFieldKey(List<DocTypeField> fields, Map<String, DocFieldKey> fieldKeyDict) {
        Map<String, String> labelByFieldKey = new HashMap<>();
        for (DocTypeField f : fields) {
            DocFieldKey key = fieldKeyDict.get(f.getFieldKey());
            String label = !ValidationUtils.isBlank(f.getLabel()) ? f.getLabel() : labelOf(key);
            if (!ValidationUtils.isBlank(label)) {
                labelByFieldKey.putIfAbsent(f.getFieldKey(), label);
            }
        }
        return labelByFieldKey;
    }

    private static String labelOf(DocFieldKey key) {
        return key != null ? key.getLabelVi() : null;
    }

    @Override
    @Transactional(readOnly = true)
    public String displayName(String docTypeCode) {
        if (ValidationUtils.isBlank(docTypeCode)) {
            return docTypeCode;
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .map(DocType::getName)
                .filter(n -> !ValidationUtils.isBlank(n))
                .orElse(docTypeCode);
    }

    private DocTypeFieldConfigDto toFieldDto(DocTypeField f) {
        DocTypeFieldConfigDto dto = new DocTypeFieldConfigDto();
        dto.setFieldKey(f.getFieldKey());
        dto.setVisibleWhen(f.getVisibleWhen());
        dto.setReadonlyWhen(f.getReadonlyWhen());
        dto.setDefaultExpr(f.getDefaultExpr());
        return dto;
    }

    private DocTypeGridConfigDto toGridDto(DocTypeGrid g, List<DocTypeField> allFields, String visibleWhen) {
        DocTypeGridConfigDto dto = new DocTypeGridConfigDto();
        dto.setGridKey(g.getGridKey());
        dto.setMinRows(g.getMinRows());
        dto.setMaxRows(g.getMaxRows());
        dto.setVisibleWhen(visibleWhen);
        dto.setCols(allFields.stream()
                .filter(f -> g.getGridKey().equals(f.getGridKey()))
                .sorted(Comparator.comparing(DocTypeField::getSortOrder))
                .map(DocTypeField::getFieldKey)
                .toList());
        return dto;
    }

    private DocFieldRuleConfigDto toRuleDto(DocFieldRule r, String fieldKey) {
        DocFieldRuleConfigDto dto = new DocFieldRuleConfigDto();
        dto.setFieldKey(fieldKey);
        dto.setRuleKind(r.getRuleKind());
        dto.setRuleParam(r.getRuleParam());
        dto.setCompareField(r.getCompareField());
        dto.setCompareOp(r.getCompareOp());
        dto.setApplyWhen(r.getApplyWhen());
        dto.setMsgKey(r.getMsgKey());
        dto.setSeverity(r.getSeverity());
        dto.setSortOrder(r.getSortOrder());
        return dto;
    }

    private DocTemplateFieldConfigDto toTemplateFieldDto(DocTemplateField t) {
        DocTemplateFieldConfigDto dto = new DocTemplateFieldConfigDto();
        dto.setPlaceholder(t.getPlaceholder());
        dto.setSourceKind(t.getSourceKind());
        dto.setFieldKey(t.getFieldKey());
        dto.setGridKey(t.getGridKey());
        dto.setFormatPattern(t.getFormatPattern());
        dto.setTransform(t.getTransform());
        dto.setDefaultText(t.getDefaultText());
        return dto;
    }
}
