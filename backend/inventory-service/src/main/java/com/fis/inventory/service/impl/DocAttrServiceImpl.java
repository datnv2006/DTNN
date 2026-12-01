package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.DocAttr;
import com.fis.inventory.repository.DocAttrRepository;
import com.fis.inventory.service.DocAttrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocAttrServiceImpl implements DocAttrService {

    private static final int IN_CLAUSE_LIMIT = 1000;

    private final DocAttrRepository repo;

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getAttrs(Long docHeaderId) {
        Map<String, String> result = new LinkedHashMap<>();
        for (DocAttr attr : repo.findByDocHeaderId(docHeaderId)) {
            result.put(attr.getFieldKey(), attr.getValue());
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        Map<Long, Map<String, String>> result = new LinkedHashMap<>();
        if (docHeaderIds == null || docHeaderIds.isEmpty()) {
            return result;
        }
        // Oracle giới hạn 1000 phần tử mỗi mệnh đề IN.
        for (int from = 0; from < docHeaderIds.size(); from += IN_CLAUSE_LIMIT) {
            List<Long> chunk = docHeaderIds.subList(from, Math.min(from + IN_CLAUSE_LIMIT, docHeaderIds.size()));
            for (DocAttr attr : repo.findByDocHeaderIdIn(chunk)) {
                result.computeIfAbsent(attr.getDocHeaderId(), k -> new LinkedHashMap<>())
                        .put(attr.getFieldKey(), attr.getValue());
            }
        }
        return result;
    }

    @Override
    public void upsertAttrs(Long docHeaderId, Map<String, String> attrs) {
        if (attrs == null) {
            return;
        }
        log.info("Upsert DOC_ATTR: docHeaderId={}, số field={}", docHeaderId, attrs.size());
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        for (Map.Entry<String, String> entry : attrs.entrySet()) {
            String fieldKey = entry.getKey();
            String value = entry.getValue();
            DocAttr existing = repo.findByDocHeaderIdAndFieldKey(docHeaderId, fieldKey);
            if (existing != null) {
                existing.setValue(value);
                existing.setUpdatedBy(username);
                existing.setUpdatedAt(now);
                repo.save(existing);
            } else {
                repo.save(DocAttr.builder()
                        .docHeaderId(docHeaderId)
                        .fieldKey(fieldKey)
                        .value(value)
                        .createdBy(username)
                        .createdAt(now)
                        .build());
            }
        }
    }

    @Override
    public void deleteByDocHeaderId(Long docHeaderId) {
        repo.deleteByDocHeaderId(docHeaderId);
    }
}
