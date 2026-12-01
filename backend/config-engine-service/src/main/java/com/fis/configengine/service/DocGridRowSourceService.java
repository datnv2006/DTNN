package com.fis.configengine.service;

import com.fis.configengine.entity.DocType;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.entity.DocTypeGrid;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeGridRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Query;
import jakarta.persistence.Tuple;
import jakarta.persistence.TupleElement;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lưới có nguồn: sinh sẵn các dòng của một lưới từ câu SQL cấu hình ở {@code DOC_TYPE_GRID.SOURCE_REF}
 * ({@code SOURCE_KIND = SQL}) — vd mỗi mặt hàng của hợp đồng một dòng, các nội dung kiểm tra mặc định.
 *
 * <p>Cùng luật với nguồn chọn của ô ({@link DocFieldOptionService}): client chỉ gửi mã chứng từ + mã lưới,
 * câu SQL luôn đọc từ DB, chỉ cho một câu SELECT; tham số {@code :TEN} bind theo giá trị ô cha FE gửi
 * (thiếu thì null). Bí danh cột của câu SQL là {@code FIELD_KEY} của cột lưới; cột không thuộc lưới bị bỏ.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocGridRowSourceService {

    static final String SOURCE_KIND_SQL = "SQL";
    /** Lưới chọn từ tồn kho (Xuất hàng theo serial) — FE vẽ bộ chọn serial, không nạp dòng bằng SQL. */
    static final String SOURCE_KIND_STOCK = "STOCK";
    /**
     * Số dòng tối đa một lần sinh. 2000 (trước 200): lưới sinh theo dòng của lưới khác nhân số dòng lên — Nhập hàng vào kho kiểu 3
     * mỗi Serial thiết bị một bộ bộ phận (vd 6 bộ phận × 100 thiết bị = 600 dòng); 200 thì cắt cụt im lặng.
     */
    static final int MAX_ROWS = 2000;

    private final DocTypeRepository docTypeRepository;
    private final DocTypeGridRepository docTypeGridRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final MessageHelper messageHelper;
    private final PlatformTransactionManager transactionManager;
    private final DocConfiguredAccessService access;

    @PersistenceContext
    private EntityManager entityManager;

    /**
     * @param params giá trị ô cha, khoá là FIELD_KEY (không phân biệt hoa thường) — bind vào {@code :FIELD_KEY}
     * @return các dòng, mỗi dòng {@code FIELD_KEY -> giá trị} chỉ gồm cột của lưới
     */
    public List<Map<String, String>> loadRows(String docTypeCode, String gridKey, Map<String, String> params) {
        DocType docType = findDocType(docTypeCode);
        DocTypeGrid grid = findGrid(docType, gridKey);
        if (!isSqlSource(grid)) {
            throw new ValidationException(messageHelper.getMessage("docGridRow.source.none", grid.getGridKey()));
        }
        String sql = grid.getSourceRef();
        if (!DocFieldOptionService.isAllowedSql(sql)) {
            log.warn("Câu SQL nguồn của lưới {} không hợp lệ (chỉ cho SELECT, không ';')", grid.getGridKey());
            throw new ValidationException(messageHelper.getMessage("docGridRow.sql.invalid", grid.getGridKey()));
        }
        Set<String> cols = gridColumns(docType, grid.getGridKey());
        Map<String, String> safeParams = params == null ? Map.of() : params;

        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        // Nhãn nguồn: câu không phân tích được ⇒ phân quyền dữ liệu ghi cảnh báo kèm nhãn này (không có giá trị tham số)
        String label = "docType=" + docTypeCode + " grid=" + grid.getGridKey() + " source=DOC_TYPE_GRID#" + grid.getDocTypeGridId();
        return readOnly.execute(status -> access.visibleGrids(docTypeCode, safeParams, Map.of(grid.getGridKey(),
                DataScopeContext.withSourceLabel(label, () -> run(sql.trim(), safeParams, cols, grid.getGridKey()))))
                .get(grid.getGridKey()));
    }

    /** Lưới có nguồn SQL thật sự (có câu SQL) — MANUAL hoặc trống là lưới nhập tay. */
    public static boolean isSqlSource(DocTypeGrid grid) {
        return grid != null && SOURCE_KIND_SQL.equalsIgnoreCase(trimToNull(grid.getSourceKind()))
                && trimToNull(grid.getSourceRef()) != null;
    }

    /** Lưới nguồn tồn kho ({@code SOURCE_KIND = STOCK}). */
    public static boolean isStockSource(DocTypeGrid grid) {
        return grid != null && SOURCE_KIND_STOCK.equalsIgnoreCase(trimToNull(grid.getSourceKind()));
    }

    /** Tên các ô cha ({@code :TEN} trong câu SQL nguồn) — FE gọi lại khi một trong các ô này đổi giá trị. */
    public static List<String> sourceParams(DocTypeGrid grid) {
        if (!isSqlSource(grid)) {
            return List.of();
        }
        return DocFieldOptionService.namedParams(grid.getSourceRef()).stream()
                .map(name -> name.toUpperCase(Locale.ROOT))
                // Tham số hệ thống (tên đăng nhập) không phải ô trên form — FE không cần theo dõi
                .filter(name -> !DocFieldOptionService.CURRENT_USERNAME.equals(name))
                .distinct()
                .toList();
    }

    private List<Map<String, String>> run(String sql, Map<String, String> params, Set<String> cols, String gridKey) {
        try {
            Query query = entityManager.createNativeQuery(sql, Tuple.class);
            for (String name : DocFieldOptionService.namedParams(sql)) {
                query.setParameter(name, DocFieldOptionService.bindValue(params, name, CoreUtils::getUsername));
            }
            query.setMaxResults(MAX_ROWS);

            @SuppressWarnings("unchecked")
            List<Tuple> tuples = query.getResultList();
            List<Map<String, String>> rows = new ArrayList<>(tuples.size());
            for (Tuple t : tuples) {
                List<String> aliases = new ArrayList<>();
                List<Object> values = new ArrayList<>();
                for (TupleElement<?> e : t.getElements()) {
                    aliases.add(e.getAlias());
                    values.add(t.get(e));
                }
                rows.add(toRow(aliases, values, cols));
            }
            return rows;
        } catch (RuntimeException e) {
            // Không đẩy chi tiết ORA-xxxxx / nội dung SQL ra ngoài; log đủ để dò lỗi cấu hình
            log.warn("Chạy SQL nguồn của lưới {} lỗi: {}", gridKey, e.getMessage());
            throw new ValidationException(messageHelper.getMessage("docGridRow.sql.failed", gridKey));
        }
    }

    /**
     * Một dòng kết quả SQL thành {@code FIELD_KEY -> giá trị}: chỉ giữ cột có bí danh trùng cột của lưới
     * (so không phân biệt hoa thường), khoá trả về viết hoa như FIELD_KEY. Tách tĩnh để kiểm thử riêng.
     */
    static Map<String, String> toRow(List<String> aliases, List<Object> values, Set<String> gridCols) {
        Map<String, String> row = new LinkedHashMap<>();
        for (int i = 0; i < aliases.size() && i < values.size(); i++) {
            String alias = aliases.get(i);
            if (alias == null) {
                continue;
            }
            String key = alias.trim().toUpperCase(Locale.ROOT);
            if (gridCols.contains(key)) {
                row.put(key, DocFieldOptionService.text(values.get(i)));
            }
        }
        return row;
    }

    private Set<String> gridColumns(DocType docType, String gridKey) {
        return docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(f -> f.getStatus() == null || f.getStatus() == 1)
                .filter(f -> gridKey.equalsIgnoreCase(f.getGridKey()))
                .map(DocTypeField::getFieldKey)
                .filter(k -> k != null && !k.isBlank())
                .map(k -> k.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }

    private DocType findDocType(String docTypeCode) {
        if (docTypeCode == null || docTypeCode.isBlank()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.docTypeCode.required"));
        }
        return docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("businessMinutes.docType.notFound", docTypeCode)));
    }

    private DocTypeGrid findGrid(DocType docType, String gridKey) {
        String norm = trimToNull(gridKey);
        return docTypeGridRepository.findByDocTypeId(docType.getDocTypeId()).stream()
                .filter(g -> g.getStatus() == null || g.getStatus() == 1)
                .filter(g -> norm != null && norm.equalsIgnoreCase(g.getGridKey()))
                .findFirst()
                .orElseThrow(() -> new ValidationException(
                        messageHelper.getMessage("docGridRow.grid.notFound", gridKey)));
    }

    private static String trimToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
