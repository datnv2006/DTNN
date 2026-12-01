package com.fis.configengine.service;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.*;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.model.request.DocPreviewContentRequest;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.impl.DocWorkflowSupport;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

/** Chỉ sửa các trường CONTENT cho phép bởi ACTION_POLICY, giữ nguyên trạng thái/chứng từ khác. */
@Service
@RequiredArgsConstructor
public class DocPreviewContentService {
    private final DocHeaderRepository headers;
    private final DocTypePolicyService policy;
    private final DocTypeConfigService configs;
    private final DocConfiguredAccessService access;
    private final DocWorkflowSupport workflow;
    private final DocContentService contents;
    private final DocFieldValidationService validation;
    private final DocTemplateRenderService renderer;
    private final MessageHelper messages;

    @Transactional(readOnly = true)
    public DocPreviewContentDto get(Long id) {
        DocHeader header = headers.findActiveById(id).orElseThrow(() -> invalid("businessMinutes.notFound"));
        requireAccess(header, false);
        return describe(header);
    }

    @Transactional
    public DocPreviewContentDto save(Long id, DocPreviewContentRequest request) {
        DocHeader header = headers.findByIdForUpdate(id).orElseThrow(() -> invalid("businessMinutes.notFound"));
        requireAccess(header, true);
        String reason = lockedReason(header);
        if (reason != null) throw new ValidationException(reason);
        List<DocTypeFieldConfigDto> fields = editableFields(header.getDocTypeCode());
        Set<String> allowed = new HashSet<>(fields.stream().map(DocTypeFieldConfigDto::getFieldKey).toList());
        if (request == null || request.contents() == null || request.contents().isEmpty()
                || !allowed.containsAll(request.contents().keySet())) {
            throw invalid("businessMinutes.preview.invalidFields");
        }
        if (!Objects.equals(revision(header, contents.getContents(id)), request.revision())) {
            throw invalid("businessMinutes.preview.stale");
        }
        contents.upsertContents(id, request.contents()); // sanitizer and storage type checks
        var attrs = new LinkedHashMap<>(workflow.getAttrs(header));
        attrs.putAll(contents.getContents(id));
        var original = configs.fetch(header.getDocTypeCode());
        var contentRules = new DocTypeConfigDto();
        contentRules.setCode(original.getCode());
        contentRules.setFields(fields);
        contentRules.setDataTypeByFieldKey(original.getDataTypeByFieldKey());
        contentRules.setLabelByFieldKey(original.getLabelByFieldKey());
        contentRules.setRules((original.getRules() == null ? List.<DocFieldRuleConfigDto>of() : original.getRules()).stream()
                .filter(r -> allowed.contains(r.getFieldKey())).toList());
        validation.validate(contentRules, DocHeaderDto.builder().docHeaderId(id).direction(header.getDirection()).attrs(attrs).build());
        if (Set.of(AppConstants.ApprovalStatus.PENDING, AppConstants.ApprovalStatus.CANCELLED)
                .contains(Objects.toString(header.getApprovalStatus(), ""))) {
            renderer.refreshPendingPreview(id);
            header.setCurrentFileKey(renderer.currentFileKey(id, AppConstants.GENERATED_DOCUMENT_LINK_ROLE));
        }
        header.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
        header.setUpdatedBy(CoreUtils.getUsername());
        headers.save(header);
        return describe(header);
    }

    private void requireAccess(DocHeader header, boolean write) {
        access.requireRecord(header.getDocTypeCode(), DocConfiguredAccessService.context(header, workflow.getAttrs(header)),
                workflow.getGridAttrs(header.getDocHeaderId()), write);
    }

    private DocPreviewContentDto describe(DocHeader header) {
        List<DocTypeFieldConfigDto> fields = editableFields(header.getDocTypeCode());
        var values = contents.getContents(header.getDocHeaderId());
        var config = configs.fetch(header.getDocTypeCode());
        String reason = lockedReason(header);
        if (reason == null) {
            try { requireAccess(header, true); }
            catch (ValidationException denied) { reason = denied.getMessage(); }
        }
        return new DocPreviewContentDto(header.getDocHeaderId(), revision(header, values), reason == null, reason,
                fields.stream().map(f -> new DocPreviewContentDto.Field(f.getFieldKey(), config.fieldLabel(f.getFieldKey()),
                        Objects.toString(values.get(f.getFieldKey()), ""))).toList());
    }

    /** Opaque content version: stable across Oracle DATE / JSON second precision, even for edits in one second. */
    private String revision(DocHeader header, Map<String, String> values) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            var parts = new ArrayList<String>();
            parts.add(Objects.toString(header.getDocHeaderId(), ""));
            parts.add(Objects.toString(header.getDocTypeCode(), ""));
            parts.add(Objects.toString(header.getApprovalStatus(), ""));
            parts.add(header.getUpdatedAt() == null ? "" : header.getUpdatedAt()
                    .truncatedTo(java.time.temporal.ChronoUnit.SECONDS).toString());
            new TreeMap<>(values).forEach((key, value) -> {
                parts.add(key); parts.add(Objects.toString(value, ""));
            });
            for (String part : parts) {
                byte[] bytes = part.getBytes(java.nio.charset.StandardCharsets.UTF_8);
                digest.update(java.nio.ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
                digest.update(bytes);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private List<DocTypeFieldConfigDto> editableFields(String code) {
        List<String> keys = policy.previewFields(code);
        if (keys.isEmpty() || !contents.contentKeys(keys).containsAll(keys)) throw invalid("businessMinutes.preview.notConfigured");
        var fields = configs.fetch(code).getFields();
        var selected = (fields == null ? List.<DocTypeFieldConfigDto>of() : fields).stream()
                .filter(f -> keys.contains(f.getFieldKey())).toList();
        if (selected.size() != keys.size()) throw invalid("businessMinutes.preview.notConfigured");
        return selected;
    }

    private String lockedReason(DocHeader header) {
        if (policy.readOnlyRecord(header.getDocTypeCode()) || AppConstants.ApprovalStatus.APPROVED.equals(header.getApprovalStatus())) {
            return messages.getMessage("businessMinutes.preview.approved");
        }
        if (!Set.of(AppConstants.ApprovalStatus.DRAFT, AppConstants.ApprovalStatus.REJECTED,
                AppConstants.ApprovalStatus.PENDING, AppConstants.ApprovalStatus.CANCELLED)
                .contains(Objects.toString(header.getApprovalStatus(), ""))) {
            return messages.getMessage("businessMinutes.preview.closed");
        }
        return null;
    }

    private ValidationException invalid(String key) { return new ValidationException(messages.getMessage(key)); }
}
