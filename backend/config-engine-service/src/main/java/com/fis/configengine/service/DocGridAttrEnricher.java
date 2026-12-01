package com.fis.configengine.service;

import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.util.CoreUtils;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Auto-fill readonly SQL-source field trong grid khi save (2026-10-15).
 * 
 * <p><b>Use case:</b> Cột lưới có {@code sourceKind="SQL"}, {@code readonlyWhen="ALWAYS"}, 
 * {@code dependsOn="COL_A,COL_B"}. Frontend chỉ gửi {@code COL_A}, {@code COL_B} (editable). 
 * Backend phải query để lấy giá trị cột readonly, rồi lưu vào {@code DOC_GRID_ATTR}.
 * 
 * <p><b>Logic:</b>
 * <ol>
 *   <li>Tìm field có {@code sourceKind="SQL"} + {@code readonlyWhen="ALWAYS"} trong grid</li>
 *   <li>Lấy câu SQL từ {@code sourceRef}</li>
 *   <li>Bind tham số từ {@code dependsOn} (cột cha trong cùng dòng)</li>
 *   <li>Query → lấy {@code VALUE} đầu tiên</li>
 *   <li>Ghi vào map row → lưu cùng các field khác</li>
 * </ol>
 * 
 * @author system
 * @since 2026-10-15
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocGridAttrEnricher {

    private static final String SOURCE_KIND_SQL = "SQL";
    private static final String READONLY_ALWAYS = "ALWAYS";
    private static final Pattern NAMED_PARAM = Pattern.compile("(?<![:\\w]):([A-Za-z_]\\w*)");
    private static final String PARAM_CURRENT_USERNAME = "CURRENT_USERNAME";

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * Auto-fill readonly SQL field vào {@code gridAttrs} trước khi lưu.
     * 
     * @param docTypeCode loại chứng từ
     * @param gridAttrs   map grid → list row (mỗi row là map field → value)
     * @return map đã enrich (mutate in-place)
     */
    public Map<String, List<Map<String, String>>> enrichGridAttrs(
            String docTypeCode, Map<String, List<Map<String, String>>> gridAttrs) {

        if (gridAttrs == null || gridAttrs.isEmpty()) {
            return gridAttrs;
        }

        Long docTypeId = docTypeRepository.findByCodeIgnoreCase(docTypeCode)
                .orElseThrow(() -> new IllegalArgumentException("DocType not found: " + docTypeCode))
                .getDocTypeId();

        List<DocTypeField> allFields = docTypeFieldRepository.findByDocTypeId(docTypeId);

        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            enrichGrid(gridEntry.getKey(), gridEntry.getValue(), allFields);
        }

        return gridAttrs;
    }

    private void enrichGrid(String gridKey, List<Map<String, String>> rows, List<DocTypeField> allFields) {
        if (rows == null || rows.isEmpty()) {
            return;
        }

        // Tìm field SQL readonly trong grid này
        List<DocTypeField> sqlReadonlyFields = allFields.stream()
                .filter(f -> gridKey.equals(f.getGridKey()))
                .filter(f -> SOURCE_KIND_SQL.equalsIgnoreCase(f.getSourceKind()))
                .filter(f -> READONLY_ALWAYS.equalsIgnoreCase(f.getReadonlyWhen()))
                .filter(f -> StringUtils.hasText(f.getSourceRef()))
                .toList();

        // Enrich từng row
        for (Map<String, String> row : rows) {
            for (DocTypeField field : sqlReadonlyFields) {
                enrichField(row, field);
            }
        }
    }

    /**
     * Query + ghi giá trị field SQL readonly vào row.
     */
    private void enrichField(Map<String, String> row, DocTypeField field) {
        String fieldKey = field.getFieldKey();

        // Nếu đã có giá trị → skip (FE gửi lên rồi)
        if (row.containsKey(fieldKey) && StringUtils.hasText(row.get(fieldKey))) {
            return;
        }

        String sql = field.getSourceRef();
        Set<String> params = extractParams(sql);
        Map<String, String> bindValues = new HashMap<>();

        // Bind tham số từ dependsOn
        if (StringUtils.hasText(field.getDependsOn())) {
            String[] deps = field.getDependsOn().split(",");
            for (String dep : deps) {
                String depKey = dep.trim();
                if (params.contains(depKey)) {
                    bindValues.put(depKey, row.get(depKey));
                }
            }
        }

        // Bind CURRENT_USERNAME
        if (params.contains(PARAM_CURRENT_USERNAME)) {
            bindValues.put(PARAM_CURRENT_USERNAME, CoreUtils.getUsername());
        }

        // Query
        String value = executeSqlQuery(sql, bindValues, fieldKey);

        if (value != null) {
            row.put(fieldKey, value);
            log.debug("Auto-fill field: {}={}", fieldKey, value);
        }
    }

    /**
     * Extract named param từ SQL.
     */
    private Set<String> extractParams(String sql) {
        Set<String> params = new HashSet<>();
        Matcher m = NAMED_PARAM.matcher(sql);
        while (m.find()) {
            params.add(m.group(1));
        }
        return params;
    }

    /**
     * Chạy SQL, trả VALUE đầu tiên hoặc null.
     */
    private String executeSqlQuery(String sql, Map<String, String> bindValues, String fieldKey) {
        try {
            Query query = entityManager.createNativeQuery(sql);

            for (Map.Entry<String, String> entry : bindValues.entrySet()) {
                query.setParameter(entry.getKey(), entry.getValue());
            }

            @SuppressWarnings("unchecked")
            List<Object[]> results = query.setMaxResults(1).getResultList();

            if (results.isEmpty()) {
                log.warn("No result for field: {}, SQL: {}, params: {}", fieldKey, sql, bindValues);
                return null;
            }

            Object[] row = results.get(0);
            // Cột đầu là VALUE (theo convention DocFieldOptionService)
            Object value = row.length > 0 ? row[0] : null;
            return value != null ? value.toString() : null;

        } catch (Exception e) {
            log.error("Failed to execute SQL for field: {}, SQL: {}, params: {}", fieldKey, sql, bindValues, e);
            return null;
        }
    }
}
