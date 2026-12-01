package com.fis.configengine.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.util.CoreUtils;
import com.fis.configengine.entity.DocAttr;
import com.fis.configengine.repository.DocAttrRepository;
import com.fis.configengine.service.DocAttrService;
import com.fis.configengine.service.DocContentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.Set;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocAttrServiceImpl implements DocAttrService {

    private static final int IN_CLAUSE_LIMIT = 1000;

    private final DocAttrRepository repo;
    /** Khoá STORAGE=CONTENT (nội dung dài, CLOB) ghi/đọc ở DOC_CONTENT — trong suốt với người gọi. */
    private final DocContentService contentService;

    @Override
    @Transactional(readOnly = true)
    public Map<String, String> getAttrs(Long docHeaderId) {
        Map<String, String> result = new LinkedHashMap<>();
        for (DocAttr attr : repo.findByDocHeaderId(docHeaderId)) {
            result.put(attr.getFieldKey(), attr.getValue());
        }
        result.putAll(contentService.getContents(docHeaderId));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Map<String, String>> getAttrsByDocHeaderIds(List<Long> docHeaderIds, java.util.Set<String> fieldKeys) {
        Map<Long, Map<String, String>> result = new LinkedHashMap<>();
        if (docHeaderIds == null || docHeaderIds.isEmpty() || fieldKeys == null || fieldKeys.isEmpty()) {
            return result;
        }
        for (int from = 0; from < docHeaderIds.size(); from += IN_CLAUSE_LIMIT) {
            List<Long> chunk = docHeaderIds.subList(from, Math.min(from + IN_CLAUSE_LIMIT, docHeaderIds.size()));
            for (DocAttr attr : repo.findByDocHeaderIdInAndFieldKeyIn(chunk, fieldKeys)) {
                result.computeIfAbsent(attr.getDocHeaderId(), k -> new LinkedHashMap<>())
                        .put(attr.getFieldKey(), attr.getValue());
            }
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
        Set<String> contentKeys = contentService.contentKeys(attrs.keySet());
        if (!contentKeys.isEmpty()) {
            Map<String, String> contents = new LinkedHashMap<>();
            contentKeys.forEach(k -> contents.put(k, attrs.get(k)));
            contentService.upsertContents(docHeaderId, contents);
        }
        // Một câu đọc mọi DOC_ATTR hiện có của chứng từ thay cho một câu / trường (P6: lưu BKCH 37 câu → 1); khoá có > 1
        // dòng (dữ liệu hỏng) vẫn tra riêng như cũ để giữ nguyên hành vi báo lỗi
        Map<String, List<DocAttr>> current = new HashMap<>();
        for (DocAttr attr : repo.findByDocHeaderId(docHeaderId)) {
            current.computeIfAbsent(attr.getFieldKey(), k -> new ArrayList<>(1)).add(attr);
        }
        for (Map.Entry<String, String> entry : attrs.entrySet()) {
            String fieldKey = entry.getKey();
            if (contentKeys.contains(fieldKey)) {
                continue;
            }
            String value = entry.getValue();
            List<DocAttr> rows = current.get(fieldKey);
            DocAttr existing = null;
            if (rows != null) {
                existing = rows.size() == 1 ? rows.getFirst() : repo.findByDocHeaderIdAndFieldKey(docHeaderId, fieldKey);
            }
            if (existing == null) {
                repo.save(DocAttr.builder()
                        .docHeaderId(docHeaderId)
                        .fieldKey(fieldKey)
                        .value(value)
                        .createdBy(username)
                        .createdAt(now)
                        .build());
            } else if (!StoredValues.same(value, existing.getValue())) {
                // Giá trị không đổi thì không ghi, để UPDATED_* chỉ phản ánh lần sửa thật
                existing.setValue(value);
                existing.setUpdatedBy(username);
                existing.setUpdatedAt(now);
                repo.save(existing);
            }
        }
        // Ghi ngay (theo lô) như trước: trước đây câu đọc từng trường đã tự đẩy các bản ghi chờ xuống DB
        repo.flush();
    }

    @Override
    public void touchByDocHeaderId(Long docHeaderId, String updatedBy, LocalDateTime updatedAt) {
        repo.touchByDocHeaderId(docHeaderId, updatedBy, updatedAt);
        contentService.touchByDocHeaderId(docHeaderId, updatedBy, updatedAt);
    }
}
