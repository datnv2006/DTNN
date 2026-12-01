package com.fis.category.service.impl;

import com.fis.category.dto.DocTemplateFieldDto;
import com.fis.category.entity.DocTemplateField;
import com.fis.category.model.mapper.DocTemplateFieldMapper;
import com.fis.category.repository.DocTemplateFieldRepository;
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
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Nạp/ghi tab "Mẫu in" — bảng ánh xạ placeholder ↔ trường ({@code DOC_TEMPLATE_FIELD}).
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTemplateFieldSync {

    private final DocTemplateFieldRepository repo;
    private final DocTemplateFieldMapper mapper;
    private final MessageHelper messageHelper;

    public List<DocTemplateFieldDto> load(Long docTypeId) {
        return mapper.toDtos(repo.findByDocTypeIdOrderBySortOrderAsc(docTypeId));
    }

    public void replace(Long docTypeId, List<DocTemplateFieldDto> templateFields) {
        if (templateFields == null) {
            return;
        }

        validateNoDuplicatePlaceholder(templateFields);

        repo.deleteByDocTypeId(docTypeId);
        // Thực thi delete trước insert lại cùng placeholder trong mô hình replace-all.
        repo.flush();
        if (templateFields.isEmpty()) {
            return;
        }

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocTemplateField> rows = new ArrayList<>(templateFields.size());
        int order = 1;
        for (DocTemplateFieldDto dto : templateFields) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getPlaceholder())) {
                continue;
            }
            rows.add(DocTemplateField.builder()
                    .docTypeId(docTypeId)
                    .placeholder(dto.getPlaceholder().trim())
                    .sourceKind(!ValidationUtils.isNullOrEmpty(dto.getSourceKind()) ? dto.getSourceKind() : "ATTR")
                    .fieldKey(dto.getFieldKey())
                    .gridKey(dto.getGridKey())
                    .formatPattern(dto.getFormatPattern())
                    .transform(dto.getTransform())
                    .defaultText(dto.getDefaultText())
                    .sortOrder(order++)
                    .status(dto.getStatus() != null ? dto.getStatus() : 1)
                    .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                    .build());
        }
        repo.saveAll(rows);
        log.info("Ghi ánh xạ mẫu in của chứng từ {} - số dòng: {}", docTypeId, rows.size());
    }

    public void deleteAllOf(Long docTypeId) {
        repo.deleteByDocTypeId(docTypeId);
    }

    private void validateNoDuplicatePlaceholder(List<DocTemplateFieldDto> templateFields) {
        Set<String> seen = new HashSet<>();
        for (DocTemplateFieldDto dto : templateFields) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getPlaceholder())) {
                continue;
            }
            String key = dto.getPlaceholder().trim();
            if (!seen.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.template.validation.duplicatePlaceholder", dto.getPlaceholder()));
            }
        }
    }
}
