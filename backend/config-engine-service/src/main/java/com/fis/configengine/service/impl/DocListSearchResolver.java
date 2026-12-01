package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.core.helper.MessageHelper;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocTypeListCol;
import com.fis.configengine.model.request.DocFieldFilter;
import com.fis.configengine.model.request.DocHeaderFilterRequest;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeListColRepository;
import com.fis.configengine.service.validation.VisibleWhenEvaluator;
import com.fis.configengine.specification.DocHeaderSpecification;
import com.fis.configengine.specification.DocHeaderSpecification.SearchField;
import jakarta.persistence.Column;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Dựng điều kiện tìm nhanh / lọc nâng cao của màn danh sách từ cấu hình DOC_TYPE_LIST_COL. */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocListSearchResolver {

    private static final String STORAGE_HEADER = "HEADER";

    /** Tên cột DOC_HEADER → field Java; khoá STORAGE=HEADER mang đúng tên cột. */
    private static final Map<String, Field> HEADER_COLUMNS = headerColumns();

    private final DocTypeListColRepository listColRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final com.fis.configengine.repository.WarehouseRepository warehouseRepository;
    private final MessageHelper messageHelper;
    private final com.fis.configengine.service.DocTypePolicyService docTypePolicyService;

    public Specification<DocHeader> resolve(DocHeaderFilterRequest filter) {
        List<DocFieldFilter> fieldFilters = filter.getFieldFilters() == null ? List.of() : filter.getFieldFilters();
        if (ValidationUtils.isBlank(filter.getDocTypeCode())) {
            if (!fieldFilters.isEmpty()) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.search.docTypeCode.required"));
            }
            return DocHeaderSpecification.keywordLike(filter.getKeyword());
        }

        List<DocTypeListCol> cols = visibleCols(listColRepository.findActiveByDocTypeCode(filter.getDocTypeCode()),
                listContext(filter.getDirection(), filter.getMethod(), filter.getProcessKey()));
        Map<String, DocFieldKey> keys = cols.isEmpty() ? Map.of()
                : docFieldKeyRepository.findByFieldKeyIn(cols.stream().map(DocTypeListCol::getFieldKey)
                        .collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(DocFieldKey::getFieldKey, k -> k, (a, b) -> a));

        List<DocTypeListCol> quickCols = cols.stream().filter(c -> isOn(c.getInQuickSearch())).toList();
        List<SearchField> quickFields = quickCols.stream()
                .filter(c -> !WAREHOUSE_ID_KEYS.contains(c.getFieldKey()))
                .map(c -> toSearchField(c, keys.get(c.getFieldKey())))
                .filter(Objects::nonNull)
                .toList();
        // Loại khai ACTION_POLICY.listDateFilterByDay (Biên bản đối chiếu chỉ tiêu CL): lọc ngày lập theo ngày; loại khác như cũ
        boolean reconcile = docTypePolicyService.listDateFilterByDay(filter.getDocTypeCode(), policyContext(filter));
        Specification<DocHeader> spec = DocHeaderSpecification.quickSearch(filter.getKeyword(), quickFields,
                warehouseIdMatches(filter.getKeyword(), quickCols));

        Map<String, String> context = listContext(filter.getDirection(), filter.getMethod(), filter.getProcessKey());
        Map<String, DocTypeListCol> advCols = cols.stream()
                .filter(c -> isOn(c.getInAdvFilter()))
                .filter(c -> VisibleWhenEvaluator.evaluate(c.getFilterWhen(), context))
                .collect(Collectors.toMap(DocTypeListCol::getFieldKey, c -> c, (a, b) -> a));
        for (DocFieldFilter fieldFilter : fieldFilters) {
            DocTypeListCol col = fieldFilter.getFieldKey() == null ? null : advCols.get(fieldFilter.getFieldKey());
            // Trạng thái suy ra từ toàn bộ cây liên kết, không phải cột HEADER hoặc DOC_ATTR.
            // Vẫn bắt buộc khóa được cấu hình là bộ lọc; DocExecutionStatusService xử lý trước phân trang.
            if (col != null && "EXECUTION_STATUS".equals(col.getFieldKey()) && "EQ".equalsIgnoreCase(col.getFilterOp())) {
                continue;
            }
            SearchField field = col == null ? null : toSearchField(col, keys.get(col.getFieldKey()));
            if (field == null) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.search.field.notFilterable"));
            }
            requireParsable(field, fieldFilter, labelOf(col, keys.get(col.getFieldKey())));
            spec = spec.and(DocHeaderSpecification.fieldFilter(field, fieldFilter, reconcile));
        }
        return spec;
    }

    /** Ngữ cảnh APPLY_WHEN của ACTION_POLICY cho danh sách: chiều / hình thức / quy trình của bộ lọc (khoá hệ thống, không phải attrs). */
    private static Map<String, String> policyContext(DocHeaderFilterRequest filter) {
        Map<String, String> ctx = new HashMap<>();
        putIfText(ctx, "DIRECTION", filter.getDirection() == null ? null : filter.getDirection().trim().toUpperCase());
        putIfText(ctx, "METHOD", filter.getMethod());
        putIfText(ctx, "PROCESS_KEY", filter.getProcessKey());
        return ctx;
    }

    private static void putIfText(Map<String, String> ctx, String key, String value) {
        if (value != null && !value.isBlank()) {
            ctx.put(key, value.trim());
        }
    }

    /**
     * Ngữ cảnh xét {@code DOC_TYPE_LIST_COL.VISIBLE_WHEN / FILTER_WHEN}: chiều + hình thức + quy trình của màn danh sách
     * (một mã chứng từ dùng chung nhập/xuất, vd Báo cáo kết quả, có cột/ô tìm/lọc khác nhau theo chiều). Khoá viết hoa,
     * giá trị rỗng khi màn không truyền.
     */
    public static Map<String, String> listContext(String direction, String method, String processKey) {
        Map<String, String> ctx = new HashMap<>();
        ctx.put("DIRECTION", direction == null ? "" : direction.trim().toUpperCase(java.util.Locale.ROOT));
        ctx.put("METHOD", method == null ? "" : method.trim());
        ctx.put("PROCESS_KEY", processKey == null ? "" : processKey.trim());
        return ctx;
    }

    /** Dòng cấu hình có {@code VISIBLE_WHEN} sai trên ngữ cảnh ⇒ không là cột, không tìm nhanh, không lọc, không xuất Excel. */
    public static List<DocTypeListCol> visibleCols(List<DocTypeListCol> cols, Map<String, String> context) {
        return cols.stream().filter(c -> VisibleWhenEvaluator.evaluate(c.getVisibleWhen(), context)).toList();
    }

    /**
     * Khoá lưu ID của một nút WAREHOUSE (Điểm kho · Kho · Ngăn · Lô · Chi cục): tìm nhanh theo TÊN, không theo số ID — tra
     * ngược tên chứa từ khoá ra tập ID rồi so với giá trị đã lưu.
     */
    static final java.util.Set<String> WAREHOUSE_ID_KEYS =
            java.util.Set.of("WAREHOUSE_ID", "STOREHOUSE_ID", "COMPARTMENT_ID", "LOT_ID", "BRANCH_UNIT_ID");

    /** Trần số ID đưa vào IN (Oracle giới hạn 1000); từ khoá quá chung chung thì cắt bớt thay vì làm vỡ truy vấn. */
    private static final int MAX_MATCHED_IDS = 900;

    private Map<String, List<String>> warehouseIdMatches(String keyword, List<DocTypeListCol> quickCols) {
        List<String> idKeys = quickCols.stream().map(DocTypeListCol::getFieldKey)
                .filter(WAREHOUSE_ID_KEYS::contains).toList();
        if (idKeys.isEmpty() || ValidationUtils.isBlank(keyword)) {
            return Map.of();
        }
        List<String> ids = warehouseRepository.findActiveIdsByNameContaining(keyword.trim()).stream()
                .limit(MAX_MATCHED_IDS).map(String::valueOf).toList();
        Map<String, List<String>> result = new HashMap<>();
        idKeys.forEach(key -> result.put(key, ids));
        return result;
    }

    private SearchField toSearchField(DocTypeListCol col, DocFieldKey key) {
        if ("EXECUTION_STATUS".equals(col.getFieldKey())) {
            return null;
        }
        String dataType = key == null ? null : key.getDataType();
        if (key != null && STORAGE_HEADER.equalsIgnoreCase(key.getStorage())) {
            Field headerField = HEADER_COLUMNS.get(col.getFieldKey().toUpperCase());
            if (headerField == null) {
                log.warn("Khoá {} khai STORAGE=HEADER nhưng DOC_HEADER không có cột này — bỏ qua khi tìm kiếm", col.getFieldKey());
                return null;
            }
            return new SearchField(col.getFieldKey(), headerField.getName(), headerField.getType(), dataType, col.getFilterOp());
        }
        return new SearchField(col.getFieldKey(), null, null, dataType, col.getFilterOp());
    }

    /** Sai định dạng (vd chữ ở ô số, ngày không theo yyyy-MM-dd) báo 400 ngay, không để vỡ lúc chạy truy vấn. */
    private void requireParsable(SearchField field, DocFieldFilter filter, String label) {
        List<String> raws = new ArrayList<>();
        Stream.of(filter.getValue(), filter.getFrom(), filter.getTo()).filter(v -> !ValidationUtils.isBlank(v)).forEach(raws::add);
        if (filter.getValues() != null) {
            filter.getValues().stream().filter(v -> !ValidationUtils.isBlank(v)).forEach(raws::add);
        }
        boolean isLike = "LIKE".equalsIgnoreCase(field.op());
        for (String raw : raws) {
            if (isLike) {
                continue;
            }
            try {
                DocHeaderSpecification.parseValue(field, raw);
            } catch (RuntimeException e) {
                throw new ValidationException(messageHelper.getMessage("businessMinutes.search.field.invalidValue", label));
            }
        }
    }

    private static String labelOf(DocTypeListCol col, DocFieldKey key) {
        if (!ValidationUtils.isBlank(col.getFilterLabel())) return col.getFilterLabel();
        if (!ValidationUtils.isBlank(col.getLabel())) return col.getLabel();
        return key != null && !ValidationUtils.isBlank(key.getLabelVi()) ? key.getLabelVi() : "";
    }

    private static boolean isOn(Integer flag) {
        return flag != null && flag == 1;
    }

    private static Map<String, Field> headerColumns() {
        Map<String, Field> result = new HashMap<>();
        for (Field field : DocHeader.class.getDeclaredFields()) {
            Column column = field.getAnnotation(Column.class);
            if (column != null && !column.name().isBlank()) {
                result.put(column.name().toUpperCase(), field);
            }
        }
        return Map.copyOf(result);
    }
}
