package com.fis.configengine.service;

import com.fis.configengine.entity.DocGridAttr;
import com.fis.configengine.repository.DocGridAttrRepository;
import com.fis.configengine.repository.DocHeaderRepository;
import com.fis.configengine.service.quality.QualityDocumentService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Phiếu kiểm tra chất lượng chọn "Theo biên bản bàn giao hồ sơ số": lấy toàn bộ chứng từ ở lưới ATTACH_DOC của
 * Biên bản bàn giao hồ sơ (QUALITY_POLICY kind HANDOVER) Đã duyệt có số đó, đổi về khoá cột của lưới HỒ SƠ KÈM THEO (DOSSIER_DOC).
 * Chỉ đọc; không nhận SQL từ client.
 */
@Service
@RequiredArgsConstructor
public class DocHandoverDossierService {

    static final String HANDOVER_GRID = "ATTACH_DOC";
    /** Khác khoá giữa hai lưới: Biên bản bàn giao ghi tổ chức giám định ở INSPECTION_ORG, PKTCL ở ATTACH_DOC_ISSUER. */
    static final String HANDOVER_ORG_KEY = "INSPECTION_ORG";
    static final String DOSSIER_ORG_KEY = "ATTACH_DOC_ISSUER";

    private final DocHeaderRepository docHeaderRepository;
    private final DocGridAttrRepository docGridAttrRepository;
    private final QualityDocumentService qualityDocuments;

    @Transactional(readOnly = true)
    public List<Map<String, String>> loadRows(String docNo) {
        if (docNo == null || docNo.isBlank()) {
            return List.of();
        }
        // Loại Biên bản bàn giao hồ sơ = loại khai QUALITY_POLICY kind HANDOVER; chưa loại nào khai ⇒ không có dòng để lấy
        List<String> handoverTypes = qualityDocuments.handoverDocTypes();
        if (handoverTypes.isEmpty()) {
            return List.of();
        }
        List<Long> ids = docHeaderRepository.findApprovedHandoverIdsByDocNo(handoverTypes, docNo.trim());
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Integer, Map<String, String>> byRow = new LinkedHashMap<>();
        for (DocGridAttr cell : docGridAttrRepository.findByDocHeaderIdOrderByGridKeyAscRowNoAsc(ids.get(0))) {
            if (!HANDOVER_GRID.equals(cell.getGridKey()) || cell.getValue() == null) {
                continue;
            }
            String key = HANDOVER_ORG_KEY.equals(cell.getFieldKey()) ? DOSSIER_ORG_KEY : cell.getFieldKey();
            byRow.computeIfAbsent(cell.getRowNo(), r -> new LinkedHashMap<>()).put(key, cell.getValue());
        }
        List<Map<String, String>> rows = new ArrayList<>();
        for (Map<String, String> row : byRow.values()) {
            if (row.values().stream().anyMatch(v -> !v.isBlank())) {
                rows.add(row);
            }
        }
        return rows;
    }
}
