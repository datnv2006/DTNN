package com.fis.category.service.impl;

import com.fis.category.constants.EndpointConfigConstants;
import com.fis.category.dto.DocTypeLookupDto;
import com.fis.category.dto.DocTypeLookupMapDto;
import com.fis.category.entity.DocTypeLookup;
import com.fis.category.entity.DocTypeLookupMap;
import com.fis.category.model.mapper.DocTypeLookupMapper;
import com.fis.category.repository.DocTypeLookupMapRepository;
import com.fis.category.repository.DocTypeLookupRepository;
import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.repository.ItgEndpointRepository;
import jakarta.persistence.Tuple;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;

import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Nạp/ghi tab "Lấy dữ liệu ngoài" ({@code DOC_TYPE_LOOKUP} + {@code DOC_TYPE_LOOKUP_MAP}) của
 * một chứng từ.
 *
 * @author system
 * @since 2026-09-22
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocTypeLookupSync {

    private final DocTypeLookupRepository lookupRepo;
    private final DocTypeLookupMapRepository mapRepo;
    private final DocTypeLookupMapper lookupMapper;
    private final ItgEndpointRepository endpointRepo;
    private final MessageHelper messageHelper;

    /** Gộp DOC_TYPE_LOOKUP + DOC_TYPE_LOOKUP_MAP thành 1 round trip (LEFT JOIN) thay vì 2. */
    public List<DocTypeLookupDto> load(Long docTypeId) {
        List<Tuple> rows = lookupRepo.findWithMapsByDocTypeId(docTypeId);
        if (rows.isEmpty()) {
            return List.of();
        }

        Map<Long, DocTypeLookup> lookupsById = new LinkedHashMap<>();
        Map<Long, List<DocTypeLookupMapDto>> mapsByLookup = new LinkedHashMap<>();
        for (Tuple row : rows) {
            DocTypeLookup lookup = row.get("lookup", DocTypeLookup.class);
            lookupsById.putIfAbsent(lookup.getDocTypeLookupId(), lookup);

            Long mapId = row.get("mapId", Long.class);
            if (mapId != null) {
                mapsByLookup.computeIfAbsent(lookup.getDocTypeLookupId(), k -> new ArrayList<>())
                        .add(DocTypeLookupMapDto.builder()
                                .docTypeLookupMapId(mapId)
                                .jsonPath(row.get("jsonPath", String.class))
                                .fieldKey(row.get("fieldKey", String.class))
                                .transform(row.get("transform", String.class))
                                .sortOrder(row.get("mapSortOrder", Integer.class))
                                .status(row.get("mapStatus", Integer.class))
                                .build());
            }
        }

        return lookupsById.values().stream().map(lk -> {
            DocTypeLookupDto dto = lookupMapper.toDto(lk);
            dto.setMap(mapsByLookup.getOrDefault(lk.getDocTypeLookupId(), List.of()));
            return dto;
        }).toList();
    }

    public void replace(Long docTypeId, List<DocTypeLookupDto> lookups) {
        if (lookups == null) {
            return;
        }

        validateNoDuplicateTrigger(lookups);

        List<Long> oldIds = lookupRepo.findByDocTypeIdOrderByDocTypeLookupIdAsc(docTypeId).stream()
                .map(DocTypeLookup::getDocTypeLookupId).toList();
        if (!oldIds.isEmpty()) {
            mapRepo.deleteByDocTypeLookupIdIn(oldIds);
        }
        lookupRepo.deleteByDocTypeId(docTypeId);
        // Thực thi delete trước insert lại cùng trigger trong mô hình replace-all.
        lookupRepo.flush();

        List<DocTypeLookupDto> valid = lookups.stream()
                .filter(lk -> lk != null && !ValidationUtils.isNullOrEmpty(lk.getTriggerField())
                        && !ValidationUtils.isNullOrEmpty(lk.getEndpointCode()))
                .toList();
        if (valid.isEmpty()) {
            return;
        }

        validateEndpoints(valid);

        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
        List<DocTypeLookup> rows = new ArrayList<>(valid.size());
        for (DocTypeLookupDto dto : valid) {
            rows.add(buildLookup(docTypeId, dto, username, now));
        }
        List<DocTypeLookup> saved = lookupRepo.saveAll(rows);

        List<DocTypeLookupMap> allMaps = new ArrayList<>();
        for (int i = 0; i < saved.size(); i++) {
            allMaps.addAll(buildLookupMaps(saved.get(i).getDocTypeLookupId(), valid.get(i).getMap(), username, now));
        }
        if (!allMaps.isEmpty()) {
            mapRepo.saveAll(allMaps);
        }

        log.info("Ghi cấu hình lấy dữ liệu ngoài của chứng từ {} - số cấu hình: {}, số ánh xạ: {}",
                docTypeId, saved.size(), allMaps.size());
    }

    private DocTypeLookup buildLookup(Long docTypeId, DocTypeLookupDto dto, String username, LocalDateTime now) {
        return DocTypeLookup.builder()
                .docTypeId(docTypeId)
                .triggerField(dto.getTriggerField().trim())
                .endpointCode(dto.getEndpointCode().trim())
                .onEditMode(!ValidationUtils.isNullOrEmpty(dto.getOnEditMode()) ? dto.getOnEditMode() : "KEEP_SNAPSHOT")
                .fillMode(!ValidationUtils.isNullOrEmpty(dto.getFillMode()) ? dto.getFillMode() : "FILL_IF_EMPTY")
                .status(dto.getStatus() != null ? dto.getStatus() : 1)
                .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                .build();
    }

    private List<DocTypeLookupMap> buildLookupMaps(Long lookupId, List<DocTypeLookupMapDto> maps,
            String username, LocalDateTime now) {
        if (CollectionUtils.isEmpty(maps)) {
            return List.of();
        }
        List<DocTypeLookupMap> rows = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        int order = 1;
        for (DocTypeLookupMapDto m : maps) {
            if (m == null || ValidationUtils.isNullOrEmpty(m.getJsonPath()) || ValidationUtils.isNullOrEmpty(m.getFieldKey())) {
                continue;
            }
            if (!seenKeys.add(m.getFieldKey().trim().toUpperCase())) {
                throw new ValidationException(messageHelper.getMessage(
                        "docType.lookup.validation.duplicateMapField", m.getFieldKey()));
            }
            rows.add(DocTypeLookupMap.builder()
                    .docTypeLookupId(lookupId)
                    .jsonPath(m.getJsonPath().trim())
                    .fieldKey(m.getFieldKey().trim())
                    .transform(m.getTransform())
                    .sortOrder(order++)
                    .status(m.getStatus() != null ? m.getStatus() : 1)
                    .createdBy(username).createdAt(now).updatedBy(username).updatedAt(now)
                    .build());
        }
        return rows;
    }

    public void deleteAllOf(Long docTypeId) {
        List<Long> ids = lookupRepo.findByDocTypeIdOrderByDocTypeLookupIdAsc(docTypeId).stream()
                .map(DocTypeLookup::getDocTypeLookupId).toList();
        if (!ids.isEmpty()) {
            mapRepo.deleteByDocTypeLookupIdIn(ids);
        }
        lookupRepo.deleteByDocTypeId(docTypeId);
    }

    /**
     * Điểm kết nối phải có thật và thuộc loại LOOKUP — {@code INTERNAL_LOOKUP} (nội bộ) hoặc
     * {@code EXTERNAL_LOOKUP} (bên thứ 3), KHÔNG phải {@code EXTERNAL_SEND} (cau-hinh-chung-tu.md §4.7, §5).
     * DB không có FOREIGN KEY tới {@code ITG_ENDPOINT} nên chỉ chốt chặn này giữ được ràng buộc.
     */
    private void validateEndpoints(List<DocTypeLookupDto> lookups) {
        for (DocTypeLookupDto dto : lookups) {
            String code = dto.getEndpointCode().trim();
            ItgEndpoint endpoint = endpointRepo.findByCode(code)
                    .orElseThrow(() -> new ValidationException(
                            messageHelper.getMessage("docType.lookup.validation.endpointNotFound", code)));
            if (!EndpointConfigConstants.LOOKUP_TYPES.contains(endpoint.getEndpointType())) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.lookup.validation.endpointType", code));
            }
        }
    }

    private void validateNoDuplicateTrigger(List<DocTypeLookupDto> lookups) {
        Set<String> seen = new HashSet<>();
        for (DocTypeLookupDto dto : lookups) {
            if (dto == null || ValidationUtils.isNullOrEmpty(dto.getTriggerField())) {
                continue;
            }
            String key = dto.getTriggerField().trim().toUpperCase();
            if (!seen.add(key)) {
                throw new ValidationException(
                        messageHelper.getMessage("docType.lookup.validation.duplicateTrigger", dto.getTriggerField()));
            }
        }
    }
}
