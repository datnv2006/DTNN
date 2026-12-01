package com.fis.category.service.impl;

import com.fis.category.dto.DocFieldRuleDto;
import com.fis.category.entity.DocFieldRule;
import com.fis.category.entity.DocTypeField;
import com.fis.category.model.mapper.DocFieldRuleMapper;
import com.fis.category.repository.DocFieldRuleRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Nạp/ghi tab "Luật kiểm tra" ({@code DOC_FIELD_RULE}) của một chứng từ.
 *
 * <p>{@code DOC_FIELD_RULE.DOC_TYPE_FIELD_ID} trỏ vào MỘT dòng {@code DOC_TYPE_FIELD} cụ thể,
 * bản nháp giữ cặp {@code GRID_KEY + FIELD_KEY} để không chuyển luật sang cột trùng khoá.
 * Client cũ thiếu GRID_KEY chỉ được resolve cột lưới khi khoá là duy nhất.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocFieldRuleSync {

    private final DocFieldRuleRepository repo;
    private final DocFieldRuleMapper mapper;
    private final MessageHelper messageHelper;

    /** Luật của 1 chứng từ — {@code fieldsOfDocType} là TOÀN BỘ dòng DOC_TYPE_FIELD (đầu form + cột lưới) của nó. */
    public List<DocFieldRuleDto> load(List<DocTypeField> fieldsOfDocType) {
        if (fieldsOfDocType.isEmpty()) {
            return List.of();
        }
        List<Long> fieldIds = fieldsOfDocType.stream().map(DocTypeField::getDocTypeFieldId).toList();
        Map<Long, String> fieldKeyById = new HashMap<>();
        Map<Long, String> gridKeyById = new HashMap<>();
        for (DocTypeField f : fieldsOfDocType) {
            fieldKeyById.put(f.getDocTypeFieldId(), f.getFieldKey());
            gridKeyById.put(f.getDocTypeFieldId(), f.getGridKey());
        }
        return repo.findByDocTypeFieldIdInOrderBySortOrderAsc(fieldIds).stream()
                .map(r -> {
                    DocFieldRuleDto dto = mapper.toDto(r);
                    dto.setFieldKey(fieldKeyById.get(r.getDocTypeFieldId()));
                    dto.setGridKey(gridKeyById.get(r.getDocTypeFieldId()));
                    return dto;
                })
                .toList();
    }

    /** Xoá mọi luật đang trỏ vào các DOC_TYPE_FIELD_ID sắp bị huỷ — gọi TRƯỚC khi field bị xoá/ghi lại. */
    public void deleteForFieldIds(Collection<Long> docTypeFieldIds) {
        if (docTypeFieldIds == null || docTypeFieldIds.isEmpty()) {
            return;
        }
        repo.deleteByDocTypeFieldIdIn(docTypeFieldIds);
    }

    /**
     * Ghi luật mới. Chỉ INSERT — dòng cũ đã được {@link #deleteForFieldIds} dọn theo ID cũ
     * trước khi {@code DocTypeFieldSync} sinh field mới (xem điều phối ở
     * {@code DocTypeServiceImpl}). {@code rules == null} = giữ nguyên (không làm gì, vì dòng cũ
     * đã bị xoá theo field cũ rồi — muốn giữ luật thì FE phải gửi lại nguyên).
     */
    public void insert(List<DocFieldRuleDto> rules, Map<String, Long> fieldIdMap) {
        if (rules == null || rules.isEmpty()) {
            return;
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocFieldRule> rows = new ArrayList<>(rules.size());
        int order = 1;
        for (DocFieldRuleDto dto : rules) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getFieldKey()) || ValidationUtils.isNullOrEmpty(dto.getRuleKind())) {
                continue;
            }
            Long fieldId = resolveFieldId(dto.getFieldKey(), dto.getGridKey(), fieldIdMap);
            String msgKey = !ValidationUtils.isNullOrEmpty(dto.getMsgKey()) ? dto.getMsgKey()
                    : "msg." + dto.getFieldKey().trim().toLowerCase() + "." + dto.getRuleKind().trim().toLowerCase();

            rows.add(DocFieldRule.builder()
                    .docTypeFieldId(fieldId)
                    .ruleKind(dto.getRuleKind().trim())
                    .ruleParam(dto.getRuleParam())
                    .compareField(dto.getCompareField())
                    .compareOp(dto.getCompareOp())
                    .applyWhen(dto.getApplyWhen())
                    .msgKey(msgKey)
                    .severity(!ValidationUtils.isNullOrEmpty(dto.getSeverity()) ? dto.getSeverity() : "ERROR")
                    .sortOrder(order++)
                    .status(dto.getStatus() != null ? dto.getStatus() : 1)
                    .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                    .build());
        }
        if (!rows.isEmpty()) {
            repo.saveAll(rows);
        }
        log.info("Ghi luật kiểm tra - số dòng: {}", rows.size());
    }

    private Long resolveFieldId(String fieldKey, String gridKey, Map<String, Long> fieldIdMap) {
        String key = fieldKey.trim();
        if (gridKey != null && !gridKey.isBlank()) {
            Long exact = fieldIdMap.get(DocTypeFieldSync.gridColKey(gridKey.trim(), key));
            if (exact != null) return exact;
            throw new ValidationException(messageHelper.getMessage("docType.rule.validation.fieldKeyNotInDocType", gridKey + "::" + key));
        }
        Long direct = fieldIdMap.get(key);
        if (direct != null) {
            return direct;
        }
        String suffix = "::" + key;
        List<Long> matches = fieldIdMap.entrySet().stream().filter(e -> e.getKey().endsWith(suffix))
                .map(Map.Entry::getValue).toList();
        if (matches.size() == 1) return matches.getFirst();
        if (matches.size() > 1) throw new ValidationException(messageHelper.getMessage(
                "docType.rule.validation.ambiguousField", fieldKey));
        throw new ValidationException(messageHelper.getMessage("docType.rule.validation.fieldKeyNotInDocType", fieldKey));
    }
}
