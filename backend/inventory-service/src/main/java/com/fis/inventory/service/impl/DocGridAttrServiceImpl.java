package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.DocGridAttr;
import com.fis.inventory.repository.DocGridAttrRepository;
import com.fis.inventory.service.DocGridAttrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@Transactional
@RequiredArgsConstructor
public class DocGridAttrServiceImpl implements DocGridAttrService {

    private final DocGridAttrRepository repo;

    @Override
    @Transactional(readOnly = true)
    public Map<String, List<Map<String, String>>> getGridAttrs(Long docHeaderId) {
        Map<String, Map<Integer, Map<String, String>>> byGridThenRow = new LinkedHashMap<>();
        for (DocGridAttr attr : repo.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(docHeaderId)) {
            byGridThenRow
                    .computeIfAbsent(attr.getGridKey(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(attr.getRowNo(), k -> new LinkedHashMap<>())
                    .put(attr.getFieldKey(), attr.getValue());
        }
        Map<String, List<Map<String, String>>> result = new LinkedHashMap<>();
        byGridThenRow.forEach((gridKey, rowsByNo) -> result.put(gridKey, new ArrayList<>(rowsByNo.values())));
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Map<String, List<Map<String, String>>>> getGridAttrsByDocHeaderIds(List<Long> docHeaderIds) {
        Map<Long, Map<String, Map<Integer, Map<String, String>>>> byDocThenGridThenRow = new LinkedHashMap<>();
        if (docHeaderIds == null || docHeaderIds.isEmpty()) {
            return Map.of();
        }
        for (DocGridAttr attr : repo.findByDocHeaderIdInOrderByDocHeaderIdAscGridKeyAscRowNoAsc(docHeaderIds)) {
            byDocThenGridThenRow
                    .computeIfAbsent(attr.getDocHeaderId(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(attr.getGridKey(), k -> new LinkedHashMap<>())
                    .computeIfAbsent(attr.getRowNo(), k -> new LinkedHashMap<>())
                    .put(attr.getFieldKey(), attr.getValue());
        }
        Map<Long, Map<String, List<Map<String, String>>>> result = new LinkedHashMap<>();
        byDocThenGridThenRow.forEach((docHeaderId, byGridThenRow) -> {
            Map<String, List<Map<String, String>>> gridResult = new LinkedHashMap<>();
            byGridThenRow.forEach((gridKey, rowsByNo) -> gridResult.put(gridKey, new ArrayList<>(rowsByNo.values())));
            result.put(docHeaderId, gridResult);
        });
        return result;
    }

    @Override
    public void replaceGridAttrs(Long docHeaderId, Map<String, List<Map<String, String>>> gridAttrs) {
        if (gridAttrs == null) {
            return;
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            String gridKey = gridEntry.getKey();
            List<Map<String, String>> rows = gridEntry.getValue();
            log.info("Thay thế dòng lưới: docHeaderId={}, gridKey={}, số dòng={}",
                    docHeaderId, gridKey, rows == null ? 0 : rows.size());
            repo.deleteByDocHeaderIdAndGridKey(docHeaderId, gridKey);
            repo.flush();
            if (CollectionUtils.isEmpty(rows)) {
                continue;
            }
            int rowNo = 1;
            for (Map<String, String> row : rows) {
                for (Map.Entry<String, String> fieldEntry : row.entrySet()) {
                    repo.save(DocGridAttr.builder()
                            .docHeaderId(docHeaderId)
                            .gridKey(gridKey)
                            .rowNo(rowNo)
                            .fieldKey(fieldEntry.getKey())
                            .value(fieldEntry.getValue())
                            .createdBy(username)
                            .createdAt(now)
                            .build());
                }
                rowNo++;
            }
        }
    }

    @Override
    public void deleteByDocHeaderId(Long docHeaderId) {
        repo.deleteByDocHeaderId(docHeaderId);
    }
}
