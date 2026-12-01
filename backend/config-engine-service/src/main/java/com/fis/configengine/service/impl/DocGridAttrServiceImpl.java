package com.fis.configengine.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.util.CoreUtils;
import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.service.DocGridAttrService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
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

    /**
     * Ghi lưới theo từng ô (dòng, khoá): ô đã lưu chỉ cập nhật khi đổi giá trị (giữ CREATED_*), ô mới thì thêm,
     * ô không còn gửi lên (dòng bị xoá / trường bị bỏ) thì xoá. Lưới không có trong {@code gridAttrs} giữ nguyên.
     */
    @Override
    public void replaceGridAttrs(Long docHeaderId, Map<String, List<Map<String, String>>> gridAttrs) {
        if (gridAttrs == null) {
            return;
        }
        String username = CoreUtils.getUsername();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        Map<String, Map<String, DocGridAttr>> savedByGrid = new HashMap<>();
        for (DocGridAttr cell : repo.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(docHeaderId)) {
            savedByGrid.computeIfAbsent(cell.getGridKey(), k -> new HashMap<>())
                    .put(cellKey(cell.getRowNo(), cell.getFieldKey()), cell);
        }
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            String gridKey = gridEntry.getKey();
            List<Map<String, String>> rows = gridEntry.getValue();
            log.info("Ghi dòng lưới: docHeaderId={}, gridKey={}, số dòng={}",
                    docHeaderId, gridKey, rows == null ? 0 : rows.size());
            Map<String, DocGridAttr> leftover = new HashMap<>(savedByGrid.getOrDefault(gridKey, Map.of()));
            saveRows(docHeaderId, gridKey, rows, leftover, username, now);
            // Chỉ xoá khoá không còn dùng — khoá thêm mới không bao giờ trùng khoá bị xoá nên không vỡ UK_DOC_GRID_ATTR_1
            repo.deleteAll(leftover.values());
        }
    }

    /** Ô khớp khoá được lấy ra khỏi {@code leftover}; phần còn lại là ô cần xoá. */
    private void saveRows(Long docHeaderId, String gridKey, List<Map<String, String>> rows,
                          Map<String, DocGridAttr> leftover, String username, LocalDateTime now) {
        if (CollectionUtils.isEmpty(rows)) {
            return;
        }
        int rowNo = 1;
        for (Map<String, String> row : rows) {
            for (Map.Entry<String, String> fieldEntry : row.entrySet()) {
                DocGridAttr saved = leftover.remove(cellKey(rowNo, fieldEntry.getKey()));
                if (saved == null) {
                    repo.save(DocGridAttr.builder()
                            .docHeaderId(docHeaderId)
                            .gridKey(gridKey)
                            .rowNo(rowNo)
                            .fieldKey(fieldEntry.getKey())
                            .value(fieldEntry.getValue())
                            .createdBy(username)
                            .createdAt(now)
                            .build());
                } else if (!StoredValues.same(fieldEntry.getValue(), saved.getValue())) {
                    saved.setValue(fieldEntry.getValue());
                    saved.setUpdatedBy(username);
                    saved.setUpdatedAt(now);
                    repo.save(saved);
                }
            }
            rowNo++;
        }
    }

    private static String cellKey(Integer rowNo, String fieldKey) {
        return rowNo + "|" + fieldKey;
    }

    @Override
    public void touchByDocHeaderId(Long docHeaderId, String updatedBy, LocalDateTime updatedAt) {
        repo.touchByDocHeaderId(docHeaderId, updatedBy, updatedAt);
    }
}
