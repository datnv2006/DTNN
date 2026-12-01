package com.fis.configengine.service.impl;

import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.validation.DocFieldValidationService;
import com.fis.configengine.service.validation.DocRowFormula;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.configengine.service.validation.DocGridCountExpr;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Trường tổng hợp từ lưới ({@code DEFAULT_EXPR} = ROW_COUNT / SUM / COUNT_DISTINCT / COUNT_IF / COUNT_FILLED / TEXT) ở ô khoá hoặc ẩn: BE tính lại khi
 * lưu và đè số FE gửi — số tổng (vd Tổng SL, Thành tiền của Lệnh nhập kho) luôn khớp lưới, không lệch số lẻ.
 */
@Component
public class DocAggregateDefaults {

    private static final Pattern AGGREGATE_GRID = Pattern.compile(
            "^(ROW_COUNT|SUM|COUNT_DISTINCT)\\(\\s*([A-Z_]\\w*)", Pattern.CASE_INSENSITIVE);
    /**
     * {@code FIRST_ROW(GRID.TEN)} hoặc {@code FIRST_ROW(GRID.TEN, GRID.DON_VI)}: tên (kèm "(đơn vị)") của người ĐẦU TIÊN có họ tên ở lưới —
     * cột danh sách "Người giao mẫu" / "Đại diện tổ chức TN" của BBBGM. Chỉ áp cho ô đầu form khoá/ẩn khai DEFAULT_EXPR dạng này.
     */
    private static final Pattern FIRST_ROW = Pattern.compile(
            "^FIRST_ROW\\(\\s*([A-Z_]\\w*)\\.([A-Z_]\\w*)\\s*(?:,\\s*([A-Z_]\\w*)\\.([A-Z_]\\w*)\\s*)?\\)$",
            Pattern.CASE_INSENSITIVE);
    /**
     * {@code JOIN_DISTINCT(GRID.COT)}: các giá trị khác nhau (bỏ ô trống) của một cột lưới theo thứ tự dòng, nối bằng "; " —
     * cột danh sách "Tên hàng" của Biên bản đối chiếu các chỉ tiêu chất lượng (md 08: các Danh mục không trùng ở bảng Tài liệu đính kèm).
     */
    private static final Pattern JOIN_DISTINCT = Pattern.compile(
            "^JOIN_DISTINCT\\(\\s*([A-Z_]\\w*)\\.([A-Z_]\\w*)\\s*\\)$", Pattern.CASE_INSENSITIVE);
    private static final String JOIN_SEPARATOR = "; ";
    private static final String SOURCE_KIND_SIGNER = "SIGNER";
    private static final String WIDGET_LABEL = "LABEL";
    private static final String ALWAYS_HIDDEN = "FALSE";

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    /** Tra họ tên người dùng cho cột nguồn SIGNER (giá trị lưu là USERNAME); null (test) thì giữ nguyên giá trị lưu. */
    private final NamedParameterJdbcTemplate jdbc;

    @Autowired
    public DocAggregateDefaults(DocTypeRepository docTypeRepository, DocTypeFieldRepository docTypeFieldRepository,
                                NamedParameterJdbcTemplate jdbc) {
        this.docTypeRepository = docTypeRepository;
        this.docTypeFieldRepository = docTypeFieldRepository;
        this.jdbc = jdbc;
    }

    public DocAggregateDefaults(DocTypeRepository docTypeRepository, DocTypeFieldRepository docTypeFieldRepository) {
        this(docTypeRepository, docTypeFieldRepository, null);
    }

    /**
     * Bản sao {@code gridAttrs} có cột công thức theo dòng ({@code DEFAULT_EXPR} kiểu {@code COST_QTY * COST_PRICE})
     * tính lại từ chính dòng đó, đè số FE gửi — gọi TRƯỚC {@link #apply} để trường tổng cộng đúng số đã tính lại.
     */
    public Map<String, List<Map<String, String>>> applyRowFormulas(String docTypeCode,
                                                                    Map<String, List<Map<String, String>>> gridAttrs) {
        if (ValidationUtils.isBlank(docTypeCode) || gridAttrs == null || gridAttrs.isEmpty()) {
            return gridAttrs;
        }
        List<DocTypeField> formulas = docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(docType -> docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()))
                .orElse(List.of()).stream()
                .filter(f -> f.getGridKey() != null && AppConstants.Status.isActive(f.getStatus())
                        && !ValidationUtils.isBlank(f.getDefaultExpr())
                        && !DocFieldExpressionEvaluator.isSourceDefault(f.getDefaultExpr())
                        // SOURCE_FIRST(): giao diện chọn sẵn lựa chọn đầu của nguồn, BE giữ giá trị gửi lên
                        && !DocFieldExpressionEvaluator.isSourceFirst(f.getDefaultExpr()))
                .toList();
        if (formulas.isEmpty()) {
            return gridAttrs;
        }
        Map<String, List<Map<String, String>>> result = new LinkedHashMap<>(gridAttrs);
        for (Map.Entry<String, List<Map<String, String>>> grid : gridAttrs.entrySet()) {
            List<DocTypeField> cols = formulas.stream()
                    .filter(f -> f.getGridKey().equalsIgnoreCase(grid.getKey()))
                    .toList();
            if (!cols.isEmpty() && grid.getValue() != null) {
                result.put(grid.getKey(), recalcRows(grid.getValue(), cols));
            }
        }
        return result;
    }

    private static List<Map<String, String>> recalcRows(List<Map<String, String>> rows, List<DocTypeField> cols) {
        List<Map<String, String>> result = new ArrayList<>();
        for (Map<String, String> row : rows) {
            Map<String, String> copy = row == null ? new LinkedHashMap<>() : new LinkedHashMap<>(row);
            for (DocTypeField col : cols) {
                if (DocRowFormula.isFormula(col.getDefaultExpr())) {
                    copy.put(col.getFieldKey(), DocRowFormula.eval(col.getDefaultExpr(), copy)
                            .map(v -> v.signum() == 0 ? "0" : v.stripTrailingZeros().toPlainString()).orElse(""));
                } else if (ValidationUtils.isBlank(copy.get(col.getFieldKey()))) {
                    DocFieldExpressionEvaluator.evalDefault(col.getDefaultExpr(), copy, Map.of())
                            .ifPresent(value -> copy.put(col.getFieldKey(), value));
                }
            }
            result.add(copy);
        }
        return result;
    }

    /**
     * Bản sao {@code attrs} có các trường tổng tính lại từ {@code gridAttrs}. Ô người dùng sửa được thì không đè
     * (FE cho tự sửa ô đích); lưới không có trong lần gửi (sửa một phần) thì giữ giá trị cũ.
     */
    public Map<String, String> apply(String docTypeCode, Map<String, String> attrs,
                                     Map<String, List<Map<String, String>>> gridAttrs) {
        if (ValidationUtils.isBlank(docTypeCode) || gridAttrs == null || gridAttrs.isEmpty()) {
            return attrs;
        }
        List<DocTypeField> fields = docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(docType -> docTypeFieldRepository.findByDocTypeId(docType.getDocTypeId()))
                .orElse(List.of());
        Map<String, String> result = attrs == null ? new LinkedHashMap<>() : new LinkedHashMap<>(attrs);
        for (DocTypeField f : fields) {
            String text = isRecalculated(f) ? recalculatedText(f, fields, result, gridAttrs) : null;
            if (text != null) {
                result.put(f.getFieldKey(), text);
            }
        }
        return result;
    }

    /** Giá trị tính lại theo DEFAULT_EXPR; {@code null} khi giữ giá trị cũ. */
    private String recalculatedText(DocTypeField f, List<DocTypeField> fields, Map<String, String> attrs,
                                    Map<String, List<Map<String, String>>> gridAttrs) {
        String expr = f.getDefaultExpr().trim();
        if (DocGridCountExpr.handles(expr)) {
            return DocGridCountExpr.eval(expr, attrs, gridAttrs).orElse(null);
        }
        Matcher firstRow = FIRST_ROW.matcher(expr);
        if (firstRow.matches()) {
            return firstRowText(firstRow, fields, gridAttrs);
        }
        Matcher join = JOIN_DISTINCT.matcher(expr);
        if (join.matches()) {
            return joinDistinctText(join, gridAttrs);
        }
        BigDecimal value = aggregateOf(f, gridAttrs);
        return value == null ? null : value.stripTrailingZeros().toPlainString();
    }

    /**
     * "Họ tên" hoặc "Họ tên (Đơn vị)" của dòng đầu tiên có họ tên; chuỗi rỗng khi lưới được gửi mà chưa có ai (xoá giá trị cũ);
     * {@code null} khi lưới không có trong lần gửi (sửa một phần) — caller giữ giá trị cũ.
     */
    private String firstRowText(Matcher m, List<DocTypeField> fields, Map<String, List<Map<String, String>>> gridAttrs) {
        String gridKey = m.group(1);
        List<Map<String, String>> rows = rowsOf(gridAttrs, gridKey).orElse(null);
        if (rows == null) {
            return null;
        }
        String nameCol = m.group(2);
        String orgCol = m.group(3) != null && m.group(3).equalsIgnoreCase(gridKey) ? m.group(4) : null;
        for (Map<String, String> row : rows) {
            String name = valueOf(row, nameCol);
            if (name.isEmpty()) {
                continue;
            }
            if (isSignerColumn(fields, gridKey, nameCol)) {
                name = fullNameOf(name);
            }
            String org = orgCol == null ? "" : valueOf(row, orgCol);
            return org.isEmpty() ? name : name + " (" + org + ")";
        }
        return "";
    }

    /** Các giá trị khác nhau của cột, nối "; "; chuỗi rỗng khi lưới gửi lên không có giá trị; {@code null} khi lưới không có trong lần gửi. */
    private static String joinDistinctText(Matcher m, Map<String, List<Map<String, String>>> gridAttrs) {
        List<Map<String, String>> rows = rowsOf(gridAttrs, m.group(1)).orElse(null);
        if (rows == null) {
            return null;
        }
        Set<String> values = new LinkedHashSet<>();
        for (Map<String, String> row : rows) {
            String value = valueOf(row, m.group(2));
            if (!value.isEmpty()) {
                values.add(value);
            }
        }
        return String.join(JOIN_SEPARATOR, values);
    }

    /** Các dòng của lưới; rỗng (Optional) khi lưới không có trong lần gửi. */
    private static Optional<List<Map<String, String>>> rowsOf(Map<String, List<Map<String, String>>> gridAttrs, String gridKey) {
        for (Map.Entry<String, List<Map<String, String>>> e : gridAttrs.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(gridKey)) {
                return Optional.of(e.getValue() == null ? List.of() : e.getValue());
            }
        }
        return Optional.empty();
    }

    private static String valueOf(Map<String, String> row, String key) {
        if (row == null) {
            return "";
        }
        for (Map.Entry<String, String> e : row.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(key)) {
                return e.getValue() == null ? "" : e.getValue().trim();
            }
        }
        return "";
    }

    private static boolean isSignerColumn(List<DocTypeField> fields, String gridKey, String fieldKey) {
        return fields.stream().anyMatch(f -> gridKey.equalsIgnoreCase(f.getGridKey()) && fieldKey.equalsIgnoreCase(f.getFieldKey())
                && AppConstants.Status.isActive(f.getStatus()) && SOURCE_KIND_SIGNER.equalsIgnoreCase(f.getSourceKind()));
    }

    /** Cột người nguồn SIGNER lưu USERNAME: đổi sang họ tên; không tra được (hoặc nhiều kết quả) thì giữ giá trị lưu. */
    private String fullNameOf(String username) {
        if (jdbc == null) {
            return username;
        }
        List<String> names = jdbc.queryForList(
                "SELECT NVL(FULL_NAME, USERNAME) FROM SYNC_USER WHERE STATUS = 1 AND LOWER(USERNAME) = :u",
                Map.of("u", username.toLowerCase(Locale.ROOT)), String.class);
        return names.size() == 1 && names.get(0) != null && !names.get(0).isBlank() ? names.get(0).trim() : username;
    }

    /** Trường đầu form đang dùng, có DEFAULT_EXPR và người dùng không tự nhập được. */
    private static boolean isRecalculated(DocTypeField f) {
        return f.getGridKey() == null && AppConstants.Status.isActive(f.getStatus())
                && !ValidationUtils.isBlank(f.getDefaultExpr()) && locked(f);
    }

    /** Giá trị tổng tính lại từ lưới; null khi không phải biểu thức tổng hợp hoặc lưới không có trong lần gửi. */
    private static BigDecimal aggregateOf(DocTypeField f, Map<String, List<Map<String, String>>> gridAttrs) {
        String expr = f.getDefaultExpr().trim().toUpperCase();
        Matcher m = AGGREGATE_GRID.matcher(expr);
        if (!m.find() || !gridAttrs.containsKey(m.group(2))) {
            return null;
        }
        return DocFieldValidationService.evalAggregateFunction(expr, gridAttrs);
    }

    /** Ô khoá (LABEL) hoặc ẩn cố định — người dùng không tự nhập được, số do hệ thống tính. */
    private static boolean locked(DocTypeField f) {
        return WIDGET_LABEL.equalsIgnoreCase(f.getWidget())
                || (f.getVisibleWhen() != null && ALWAYS_HIDDEN.equalsIgnoreCase(f.getVisibleWhen().trim()));
    }
}
