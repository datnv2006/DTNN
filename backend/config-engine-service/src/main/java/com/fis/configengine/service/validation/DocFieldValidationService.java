package com.fis.configengine.service.validation;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeFieldConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import static com.fis.configengine.constants.AppConstants.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.IntFunction;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Validate giá trị {@code attrs}/{@code gridAttrs} submit lên theo cấu hình {@code DOC_FIELD_RULE}
 * của loại chứng từ (lấy qua {@code DocTypeConfigService}).
 *
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocFieldValidationService {

    /** RULE_PARAM của MIN/MAX kiểu ngày = ngày hiện tại. */
    private static final String TODAY = "TODAY";
    /** {@code {FIELD_KEY}} trong câu báo nguyên văn — chữ hoa, không trùng {@code {0}}/{@code {1}} của tham số luật. */
    private static final Pattern FIELD_TOKEN = Pattern.compile("\\{([A-Z][A-Z0-9_]*)}");
    /** Loại luật do dịch vụ quyền truy cập / chính sách thao tác / thành viên nguồn xử lý, không kiểm ở đây. */
    private static final Set<String> NON_FIELD_RULE_KINDS = Set.of("ACCESS_SCOPE", "ACTION_POLICY", "SOURCE_MEMBER", "QUALITY_POLICY",
            DocConditionalLabels.RULE_KIND, com.fis.configengine.service.approval.DocTeamSigners.RULE_KIND);
    /** RULE_PARAM ngày tương đối: {@code TODAY}, {@code TODAY-2}, {@code TODAY+1} (ngày hiện tại ± số ngày). */
    private static final Pattern TODAY_OFFSET_PATTERN =
            Pattern.compile("^TODAY\\s*(?:([+-])\\s*(\\d{1,3}))?$", Pattern.CASE_INSENSITIVE);

    private static final Pattern FUNCTION_PATTERN = Pattern.compile("^(" + ExprAggregateFunction.ROW_COUNT
            + "|" + ExprAggregateFunction.SUM + "|" + ExprAggregateFunction.COUNT_DISTINCT + ")\\(([^)]++)\\)$");
    // Quantifier sở hữu (++, *+): các phần liền kề không chồng ký tự nên không cần quay lui — kết quả khớp không đổi.
    private static final String AGGREGATE_TERM = "[A-Z_]++\\([^)]++\\)";
    private static final Pattern AGGREGATE_TERM_PATTERN = Pattern.compile(AGGREGATE_TERM);
    /**
     * EXPR so ngưỡng: {@code <HÀM>(...) [+ <HÀM>(...)]... <op> <số>} — op phải đứng trước '=' của dạng
     * {@code FIELD = HÀM(...)}. Cộng nhiều hàm để tính tổng nhiều lưới, vd {@code ROW_COUNT(A) + ROW_COUNT(B) >= 1}.
     */
    private static final Pattern AGGREGATE_BOUND_PATTERN = Pattern.compile("^(" + AGGREGATE_TERM + "(?:\\s*+\\+\\s*+"
            + AGGREGATE_TERM + ")*+)\\s*+(<=|>=|!=|<>|<|>|=)\\s*+(-?\\d++(?:\\.\\d++)?)$");
    /**
     * EXPR so trường với hàm: {@code <FIELD_KEY> <op> <HÀM>(...)}, op ∈ {@code <= >= < >} (vd {@code ACTUAL_QTY >=
     * ROW_COUNT(SERIAL)} — số serial không vượt Số lượng thực nhập, nhap-hang-vao-kho.md vòng 8 Q17). Dạng {@code =} giữ
     * nhánh cũ.
     */
    private static final Pattern FIELD_COMPARE_PATTERN =
            Pattern.compile("^([A-Za-z_]\\w*+)\\s*+(<=|>=|<|>)\\s*+(" + AGGREGATE_TERM + "(?:\\s*+\\+\\s*+"
                    + AGGREGATE_TERM + ")*+)$");

    private final MessageHelper messageHelper;
    private final DocUniqueValueChecker uniqueValueChecker;
    /**
     * Tính lại cột giới hạn của {@code SUM_SCOPED} từ nguồn khi cột đó do BE tự tính (nguồn SQL, chỉ đọc luôn). Tiêm qua setter để
     * các chỗ dựng tay dịch vụ (test) giữ hành vi cũ: không có ⇒ dùng giá trị dòng client gửi.
     */
    private DocGridServerValues gridServerValues;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setGridServerValues(DocGridServerValues gridServerValues) {
        this.gridServerValues = gridServerValues;
    }

    /**
     * Kiểm lúc LƯU ({@code STEP = 'SAVE'}): bỏ qua luật khai {@code APPLY_WHEN} theo {@code STEP = 'SUBMIT'}.
     *
     * @param dto phải mang {@code direction} (phạm vi so trùng của UNIQUE) và {@code docHeaderId}
     *            của chứng từ đang sửa ({@code null} khi tạo mới)
     */
    public void validate(DocTypeConfigDto config, DocHeaderDto dto) {
        validate(config, dto, DocFieldExpressionEvaluator.STEP_SAVE);
    }

    /** Kiểm lúc GỬI DUYỆT ({@code STEP = 'SUBMIT'}): thêm các luật chỉ áp dụng khi gửi duyệt. */
    public void validateForSubmit(DocTypeConfigDto config, DocHeaderDto dto) {
        validate(config, dto, DocFieldExpressionEvaluator.STEP_SUBMIT);
    }

    private void validate(DocTypeConfigDto baseConfig, DocHeaderDto dto, String step) {
        Map<String, String> attrs = dto.getAttrs() != null ? dto.getAttrs() : Map.of();
        // Nhãn ô theo hình thức (luật LABEL) — câu báo lỗi dùng đúng tên ô người dùng đang thấy
        DocTypeConfigDto config = DocConditionalLabels.withLabels(baseConfig, () -> DocFieldExpressionEvaluator.buildContext(
                dto, attrs, dto.getDirection(), dto.getDocHeaderId() != null));
        Map<String, List<Map<String, String>>> gridAttrs = dto.getGridAttrs() != null ? dto.getGridAttrs() : Map.of();
        Set<String> gridFieldKeys = buildGridFieldKeySet(config);
        Set<String> headerFieldKeys = buildHeaderFieldKeySet(config);
        RuleContext ctx = new RuleContext(config, attrs, gridAttrs, buildDataTypeIndex(config),
                new DocUniqueValueChecker.UniqueScope(config.getCode(), dto.getDirection(), dto.getDocHeaderId()));

        validateGridRowCounts(config, attrs, gridAttrs);
        Set<String> hiddenFieldKeys = hiddenHeaderFieldKeys(config, dto, attrs);

        List<DocFieldRuleConfigDto> rules = config.getRules() == null ? List.of() : config.getRules();
        Map<String, String> stepContext = null;
        for (DocFieldRuleConfigDto rule : rules) {
            // Executed by generic access, action and source-membership services.
            if (isNonFieldRule(rule)) {
                continue;
            }
            String fieldKey = rule.getFieldKey();
            boolean isGridField = isGridField(rule, headerFieldKeys, gridFieldKeys);
            // APPLY_WHEN tính bằng bộ đánh giá biểu thức đầy đủ (=, !=, [NOT] IN, AND/OR — cùng ngữ pháp FE
            // evaluateApplyWhen) trên ngữ cảnh chuẩn: mọi luật đầu form, và luật cột lưới có nhắc biến STEP
            boolean stepRule = DocFieldExpressionEvaluator.mentions(rule.getApplyWhen(), DocFieldExpressionEvaluator.STEP);
            boolean conditional = rule.getApplyWhen() != null && !rule.getApplyWhen().isBlank() && (stepRule || !isGridField);
            if (conditional && stepContext == null) {
                stepContext = stepContext(dto, attrs, step);
            }

            // Trường đang ẩn theo ĐIỀU KIỆN VISIBLE_WHEN: người dùng không thấy, không nhập được ⇒ không kiểm tra luật
            // (giá trị đã lưu của nó vẫn được giữ — xem DocAttrService). VISIBLE_WHEN = FALSE (luôn ẩn, giá trị tự
            // suy ra — LABEL/READONLY ALWAYS) KHÔNG nằm trong tập này: luật của nó vẫn phải được kiểm.
            if (!isGridField && hiddenFieldKeys.contains(fieldKey)) {
                log.debug("Bỏ qua luật {} của trường đang ẩn theo VISIBLE_WHEN: {}", rule.getRuleKind(), fieldKey);
            } else if (ruleApplies(rule, stepRule, stepContext, isGridField)) {
                validateRule(ctx, rule, fieldKey, isGridField);
            }
        }
    }

    private static boolean isNonFieldRule(DocFieldRuleConfigDto rule) {
        return rule.getRuleKind() != null && NON_FIELD_RULE_KINDS.contains(rule.getRuleKind().toUpperCase(Locale.ROOT));
    }

    private boolean ruleApplies(DocFieldRuleConfigDto rule, boolean stepRule, Map<String, String> stepContext,
                                boolean isGridField) {
        if (stepRule || !isGridField) {
            return DocFieldExpressionEvaluator.appliesWhen(rule.getApplyWhen(), stepContext);
        }
        return gridApplyWhenMatches(rule);
    }

    /** Ngữ cảnh chuẩn như {@code VISIBLE_WHEN} cộng biến {@code STEP}; STEP luôn thắng ô cùng tên trong form. */
    private static Map<String, String> stepContext(DocHeaderDto dto, Map<String, String> attrs, String step) {
        Map<String, String> ctx = DocFieldExpressionEvaluator.buildContext(dto, attrs, dto.getDirection(),
                dto.getDocHeaderId() != null);
        ctx.put(DocFieldExpressionEvaluator.STEP, step);
        return ctx;
    }

    /** Dữ liệu chung của một lượt validate, truyền xuống từng luật. */
    private record RuleContext(DocTypeConfigDto config, Map<String, String> attrs,
                               Map<String, List<Map<String, String>>> gridAttrs,
                               Map<String, String> dataTypeByFieldKey,
                               DocUniqueValueChecker.UniqueScope uniqueScope) {
    }

    private static boolean isGridField(DocFieldRuleConfigDto rule, Set<String> headerFieldKeys,
                                       Set<String> gridFieldKeys) {
        String fieldKey = rule.getFieldKey();
        return rule.getGridKey() != null || (!headerFieldKeys.contains(fieldKey) && gridFieldKeys.contains(fieldKey));
    }

    private void validateRule(RuleContext ctx, DocFieldRuleConfigDto rule, String fieldKey, boolean isGridField) {
        DocTypeConfigDto config = ctx.config();
        if (FieldRuleKind.EXPR.equalsIgnoreCase(rule.getRuleKind())) {
            validateExprRule(ctx, rule, fieldKey, isGridField);
        } else if (FieldRuleKind.UNIQUE.equalsIgnoreCase(rule.getRuleKind())) {
            if (isGridField) {
                validateGridUnique(config, rule, fieldKey, ctx.gridAttrs(), ctx.uniqueScope());
            } else {
                validateHeaderUnique(config, rule, fieldKey, ctx.attrs(), ctx.uniqueScope());
            }
        } else if (FieldRuleKind.SUM_SCOPED.equalsIgnoreCase(rule.getRuleKind())) {
            if (isGridField) {
                validateGridSumScoped(config, rule, fieldKey, ctx.attrs(), ctx.gridAttrs(), ctx.uniqueScope());
            }
        } else if (FieldRuleKind.UNIQUE_SCOPED.equalsIgnoreCase(rule.getRuleKind())) {
            if (isGridField) {
                validateGridUniqueScoped(config, rule, fieldKey, ctx.attrs(), ctx.gridAttrs(), ctx.uniqueScope());
            } else {
                validateHeaderUniqueScoped(config, rule, fieldKey, ctx.attrs(), ctx.uniqueScope());
            }
        } else if (isGridField) {
            validateGridRule(config, rule, fieldKey, ctx.gridAttrs(), ctx.dataTypeByFieldKey());
        } else if (!FieldRuleKind.COMPARE.equalsIgnoreCase(rule.getRuleKind())
                || DocCompareUnitGuard.allows(rule.getRuleParam(), ctx.attrs(), ctx.gridAttrs())) {
            // COMPARE khai SAME_UNIT(...): khác ĐVT (chưa có hệ số quy đổi) thì không so — xem DocCompareUnitGuard
            validateHeaderRule(config, rule, fieldKey, ctx.attrs(), ctx.dataTypeByFieldKey());
        }
    }

    private void validateExprRule(RuleContext ctx, DocFieldRuleConfigDto rule, String fieldKey, boolean isGridField) {
        if (!isGridField) {
            evalExprRule(ctx.config(), rule, fieldKey, ctx.attrs().get(fieldKey), ctx.gridAttrs());
            return;
        }
        // Dạng so ngưỡng tính trên cả lưới nên gắn được vào chính cột, vd SUM(DELIVERER_MEMBERS.IS_SIGNER) <= 1
        if (rule.getRuleParam() != null && AGGREGATE_BOUND_PATTERN.matcher(rule.getRuleParam().trim()).matches()) {
            evalExprRule(ctx.config(), rule, fieldKey, null, ctx.gridAttrs());
        } else {
            log.warn("Rule EXPR trên field lưới ({}) chưa hỗ trợ — tài liệu chỉ có ví dụ " +
                    "EXPR trên field đầu form, bỏ qua", fieldKey);
        }
    }

    /**
     * Số dòng của lưới theo {@code MIN_ROWS}/{@code MAX_ROWS}; lưới đang ẩn theo VISIBLE_WHEN của khối GRID
     * thì bỏ qua (vd mỗi Loại quyết định chỉ hiện một lưới). Dòng mà mọi ô đều trống không tính.
     */
    private void validateGridRowCounts(DocTypeConfigDto config, Map<String, String> attrs,
                                       Map<String, List<Map<String, String>>> gridAttrs) {
        if (config.getGrids() == null) {
            return;
        }
        for (DocTypeGridConfigDto grid : config.getGrids()) {
            validateGridRowCount(config, grid, attrs, gridAttrs);
        }
    }

    private void validateGridRowCount(DocTypeConfigDto config, DocTypeGridConfigDto grid, Map<String, String> attrs,
                                      Map<String, List<Map<String, String>>> gridAttrs) {
        boolean hasMin = grid.getMinRows() != null && grid.getMinRows() > 0;
        boolean hasMax = grid.getMaxRows() != null && grid.getMaxRows() > 0;
        if ((!hasMin && !hasMax) || !VisibleWhenEvaluator.evaluate(grid.getVisibleWhen(), attrs)) {
            return;
        }
        long count = countFilledRows(gridAttrs.get(grid.getGridKey()));
        if (hasMin && count < grid.getMinRows()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.grid.minRows",
                    config.gridName(grid.getGridKey()), grid.getMinRows()));
        }
        if (hasMax && count > grid.getMaxRows()) {
            throw new ValidationException(messageHelper.getMessage("businessMinutes.validation.grid.maxRows",
                    config.gridName(grid.getGridKey()), grid.getMaxRows()));
        }
    }

    private static long countFilledRows(List<Map<String, String>> rows) {
        if (rows == null) {
            return 0;
        }
        return rows.stream()
                .filter(row -> row != null && row.values().stream().anyMatch(v -> !isBlank(v)))
                .count();
    }

    /**
     * Các trường đầu form đang ẩn theo {@code DOC_TYPE_FIELD.VISIBLE_WHEN}, tính trên giá trị form + ngữ cảnh
     * chuẩn ({@link DocFieldExpressionEvaluator#buildContext}). Cột lưới không xét: FE không ẩn từng cột lưới.
     */
    private static Set<String> hiddenHeaderFieldKeys(DocTypeConfigDto config, DocHeaderDto dto,
                                                     Map<String, String> attrs) {
        if (config.getFields() == null) {
            return Set.of();
        }
        Map<String, String> ctx = null;
        Set<String> hidden = new HashSet<>();
        for (DocTypeFieldConfigDto field : config.getFields()) {
            String expr = field.getVisibleWhen();
            // Hằng FALSE = luôn ẩn (như isAlwaysHidden ở FE) ⇒ ô tự suy giá trị, vẫn kiểm luật
            if (expr == null || expr.isBlank() || "FALSE".equalsIgnoreCase(expr.trim())) {
                continue;
            }
            if (ctx == null) {
                ctx = DocFieldExpressionEvaluator.buildContext(dto, attrs, dto.getDirection(),
                        dto.getDocHeaderId() != null);
            }
            if (!DocFieldExpressionEvaluator.isVisible(expr, ctx)) {
                hidden.add(field.getFieldKey());
            }
        }
        return hidden;
    }

    /** Vị trí ô lỗi trong lưới theo cách người dùng nhìn thấy trên màn hình: nhãn cột + tên lưới + số dòng. */
    private static String gridCellLabel(DocTypeConfigDto config, String columnLabel, String gridKey, int rowNo) {
        return columnLabel + " (bảng " + config.gridName(gridKey) + ", dòng " + rowNo + ")";
    }

    // ==== header field ====

    private void validateHeaderRule(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                    Map<String, String> attrs, Map<String, String> dataTypeByFieldKey) {
        String value = attrs.get(fieldKey);
        String dataType = dataTypeByFieldKey.get(fieldKey);
        applyRule(config, rule, config.fieldLabel(fieldKey), value, dataType,
                attrs::get);
    }

    // ==== grid field: áp rule cho TỪNG dòng của lưới chứa field đó ====

    private void validateGridRule(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                  Map<String, List<Map<String, String>>> gridAttrs,
                                  Map<String, String> dataTypeByFieldKey) {
        String dataType = dataTypeByFieldKey.get(fieldKey);
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            List<Map<String, String>> rows = gridEntry.getValue();
            // Chỉ lưới chứa cột của luật — lưới khác (vd Đính kèm) không có cột đó, áp vào là báo trống nhầm
            if (rows == null || (rule.getGridKey() != null && !rule.getGridKey().equalsIgnoreCase(gridEntry.getKey()))) {
                continue;
            }
            for (int i = 0; i < rows.size(); i++) {
                Map<String, String> row = rows.get(i);
                if (rule.getGridKey() == null && !row.containsKey(fieldKey)) {
                    // Không rõ lưới của luật: dòng không có cột này thuộc lưới khác — bỏ qua
                    continue;
                }
                String value = row.get(fieldKey);
                int rowNo = i + 1;
                applyRule(config, rule, gridCellLabel(config, config.fieldLabel(fieldKey), gridEntry.getKey(), rowNo),
                        value, dataType, row::get);
            }
        }
    }

    private void validateHeaderUnique(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                      Map<String, String> attrs, DocUniqueValueChecker.UniqueScope scope) {
        if (uniqueKeys(rule, fieldKey).size() > 1) {
            log.warn("UNIQUE theo tổ hợp chỉ áp cho lưới, bỏ qua trên field đầu form {}", fieldKey);
            return;
        }
        String value = normalizeForUnique(attrs.get(fieldKey));
        if (value.isEmpty()) {
            return;
        }
        if (uniqueValueChecker.existsInOtherDoc(requireScope(scope), fieldKey, value)) {
            fail(isSeverityError(rule), rule, config.fieldLabel(fieldKey),
                    "\"" + value + "\" đã tồn tại ở chứng từ khác, vui lòng nhập giá trị khác");
        }
    }

    /**
     * Luật khai {@code GRID_KEY} chỉ áp cho đúng lưới đó. Hai lưới có cùng tên cột (BBGN_X: Bên giao / Bên nhận đều có Họ
     * tên) mà không lọc thì luật của lưới này bị áp sang lưới kia — báo trùng nhầm. Luật không khai lưới: như cũ, mọi lưới có cột.
     */
    private static boolean appliesToGrid(DocFieldRuleConfigDto rule, String gridKey) {
        return rule.getGridKey() == null || rule.getGridKey().equalsIgnoreCase(gridKey);
    }

    private void validateGridUnique(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                    Map<String, List<Map<String, String>>> gridAttrs,
                                    DocUniqueValueChecker.UniqueScope scope) {
        List<String> keys = uniqueKeys(rule, fieldKey);
        // Luật tổ hợp: người dùng cần biết trùng theo những cột nào, không chỉ cột đầu tiên.
        String columnLabel = keys.stream().map(config::fieldLabel).collect(Collectors.joining(" + "));
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            String gridKey = gridEntry.getKey();
            List<Map<String, String>> rows = gridEntry.getValue();
            if (rows == null || !appliesToGrid(rule, gridKey)
                    || rows.stream().noneMatch(row -> row.containsKey(fieldKey))) {
                continue;
            }
            IntFunction<String> cellLabel = rowNo -> gridCellLabel(config, columnLabel, gridKey, rowNo);
            Map<List<String>, Integer> firstRowByTuple = checkDuplicateRows(rule, keys, rows, cellLabel);
            if (keys.size() == 1) {
                checkUniqueInOtherDocs(rule, scope, gridKey, fieldKey, firstRowByTuple, cellLabel);
            }
        }
    }

    /** Báo dòng trùng tổ hợp trong cùng lưới; trả tổ hợp giá trị → số dòng (1-based) xuất hiện đầu tiên. */
    private Map<List<String>, Integer> checkDuplicateRows(DocFieldRuleConfigDto rule, List<String> keys,
                                                          List<Map<String, String>> rows,
                                                          IntFunction<String> cellLabel) {
        boolean severityError = isSeverityError(rule);
        Map<List<String>, Integer> firstRowByTuple = new LinkedHashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            List<String> tuple = keys.stream().map(k -> normalizeForUnique(row.get(k))).toList();
            if (tuple.stream().allMatch(String::isEmpty)) {
                continue;
            }
            Integer firstRow = firstRowByTuple.putIfAbsent(tuple, i + 1);
            if (firstRow != null) {
                fail(severityError, rule, cellLabel.apply(i + 1), "trùng với dòng " + firstRow);
            }
        }
        return firstRowByTuple;
    }

    private void checkUniqueInOtherDocs(DocFieldRuleConfigDto rule, DocUniqueValueChecker.UniqueScope scope,
                                        String gridKey, String fieldKey, Map<List<String>, Integer> firstRowByTuple,
                                        IntFunction<String> cellLabel) {
        boolean severityError = isSeverityError(rule);
        for (Map.Entry<List<String>, Integer> entry : firstRowByTuple.entrySet()) {
            String value = entry.getKey().get(0);
            if (uniqueValueChecker.existsInOtherDoc(requireScope(scope), gridKey, fieldKey, value)) {
                fail(severityError, rule, cellLabel.apply(entry.getValue()),
                        "\"" + value + "\" đã tồn tại ở chứng từ khác, vui lòng nhập giá trị khác");
            }
        }
    }

    /**
     * {@code UNIQUE_SCOPED}: giá trị của cột lưới không được trùng với chứng từ cùng loại + cùng chiều thuộc CÙNG
     * PHẠM VI (khoá đầu form đầu tiên có giá trị trong {@code RULE_PARAM}). Chỉ kiểm khi TẠO MỚI — chứng từ đang
     * sửa (kể cả Từ chối sửa lại) không bị kiểm lại, nên dữ liệu cũ đã trùng không chặn việc sửa chính nó.
     * Không xác định được phạm vi (khoá đều trống) thì không kiểm, để việc chọn phạm vi do luật REQUIRED lo.
     */
    private void validateGridUniqueScoped(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                          Map<String, String> attrs,
                                          Map<String, List<Map<String, String>>> gridAttrs,
                                          DocUniqueValueChecker.UniqueScope scope) {
        if (scope.selfDocHeaderId() != null) {
            return;
        }
        List<String> scopeKeys = rule.getRuleParam() == null || rule.getRuleParam().isBlank()
                ? List.of() : uniqueKeys(rule, fieldKey);
        if (scopeKeys.isEmpty()) {
            log.warn("UNIQUE_SCOPED thiếu RULE_PARAM (khoá phạm vi), bỏ qua luật trên {}", fieldKey);
            return;
        }
        String scopeKey = scopeKeys.stream()
                .filter(key -> !normalizeForUnique(attrs.get(key)).isEmpty())
                .findFirst().orElse(null);
        if (scopeKey == null) {
            return;
        }
        String scopeValue = normalizeForUnique(attrs.get(scopeKey));
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            List<Map<String, String>> rows = gridEntry.getValue();
            if (rows != null && appliesToGrid(rule, gridEntry.getKey())
                    && rows.stream().anyMatch(row -> row.containsKey(fieldKey))) {
                checkGridRowsInScope(config, rule, fieldKey, gridEntry, scope, scopeKey, scopeValue);
            }
        }
    }

    /**
     * {@code UNIQUE_SCOPED} trên trường đầu form: giá trị không trùng với chứng từ cùng loại + cùng chiều thuộc CÙNG PHẠM VI
     * (khoá đầu form đầu tiên có giá trị trong {@code RULE_PARAM}) — vd một Ngăn/Lô một BB kiểm kê trong một QĐ kiểm kê, một
     * nhà kho một BC kiểm kê (BA chốt vòng 8). Khác bản lưới: kiểm cả khi SỬA (trừ chính nó) vì người dùng đổi được ô; chứng
     * từ Đã hủy / Từ chối không tính. Thiếu phạm vi hoặc giá trị thì không kiểm.
     */
    private void validateHeaderUniqueScoped(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                            Map<String, String> attrs, DocUniqueValueChecker.UniqueScope scope) {
        List<String> scopeKeys = rule.getRuleParam() == null || rule.getRuleParam().isBlank()
                ? List.of() : uniqueKeys(rule, fieldKey);
        if (scopeKeys.isEmpty()) {
            log.warn("UNIQUE_SCOPED thiếu RULE_PARAM (khoá phạm vi), bỏ qua luật trên {}", fieldKey);
            return;
        }
        String value = normalizeForUnique(attrs.get(fieldKey));
        String scopeKey = scopeKeys.stream()
                .filter(key -> !normalizeForUnique(attrs.get(key)).isEmpty())
                .findFirst().orElse(null);
        if (value.isEmpty() || scopeKey == null) {
            return;
        }
        String scopeValue = normalizeForUnique(attrs.get(scopeKey));
        if (uniqueValueChecker.existsHeaderInScope(requireScope(scope), fieldKey, value, scopeKey, scopeValue)) {
            fail(isSeverityError(rule), rule, config.fieldLabel(fieldKey),
                    "đã có chứng từ khác cùng " + config.fieldLabel(scopeKey) + " cho giá trị này");
        }
    }

    /**
     * {@code SUM_SCOPED} (cột lưới số): với mỗi giá trị khoá dòng, tổng cột trên chính chứng từ + các chứng từ khác cùng loại,
     * chiều và phạm vi (trừ Đã hủy) không vượt cột giới hạn {@code COMPARE_FIELD} của dòng — vd Lệnh nhập kho: nhiều lệnh
     * cùng hàng, tổng SL ≤ SL hàng trên hợp đồng (lenh-nhap-kho.md, BA chốt vòng 8 Q13). Thiếu phạm vi / giới hạn thì bỏ qua.
     * Cột giới hạn do BE tự tính (nguồn SQL, {@code READONLY_WHEN = ALWAYS}) thì lấy từ nguồn, bỏ giá trị client gửi.
     */
    private void validateGridSumScoped(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                       Map<String, String> attrs, Map<String, List<Map<String, String>>> gridAttrs,
                                       DocUniqueValueChecker.UniqueScope scope) {
        String param = rule.getRuleParam() == null ? "" : rule.getRuleParam();
        int semi = param.indexOf(';');
        String limitField = rule.getCompareField();
        if (semi < 0 || limitField == null || limitField.isBlank()) {
            log.warn("SUM_SCOPED cần RULE_PARAM '<phạm vi>;<khoá dòng>' và COMPARE_FIELD, bỏ qua luật trên {}", fieldKey);
            return;
        }
        String rowKey = param.substring(semi + 1).trim();
        String scopeKey = Arrays.stream(param.substring(0, semi).split(",")).map(String::trim)
                .filter(k -> !k.isEmpty() && !normalizeForUnique(attrs.get(k)).isEmpty())
                .findFirst().orElse(null);
        if (scopeKey == null || rowKey.isEmpty()) {
            return;
        }
        String scopeValue = normalizeForUnique(attrs.get(scopeKey));
        for (Map.Entry<String, List<Map<String, String>>> gridEntry : gridAttrs.entrySet()) {
            List<Map<String, String>> rows = gridEntry.getValue();
            if (rows == null || !appliesToGrid(rule, gridEntry.getKey())
                    || rows.stream().noneMatch(row -> row.containsKey(fieldKey))) {
                continue;
            }
            checkRowSums(config, rule, new SumTarget(fieldKey, rowKey, limitField.trim(), gridEntry.getKey(), attrs, rows),
                    scope, scopeKey, scopeValue);
        }
    }

    /**
     * Cột cộng ({@code fieldKey}), khoá dòng, cột giới hạn, lưới của một luật {@code SUM_SCOPED} cùng thuộc tính đầu form
     * và các dòng của lưới đó.
     */
    private record SumTarget(String fieldKey, String rowKey, String limitField, String gridKey,
                             Map<String, String> attrs, List<Map<String, String>> rows) {
    }

    private void checkRowSums(DocTypeConfigDto config, DocFieldRuleConfigDto rule, SumTarget target,
                              DocUniqueValueChecker.UniqueScope scope, String scopeKey, String scopeValue) {
        List<Map<String, String>> rows = target.rows();
        String fieldKey = target.fieldKey();
        String rowKey = target.rowKey();
        String limitField = target.limitField();
        String gridKey = target.gridKey();
        boolean serverLimit = gridServerValues != null
                && gridServerValues.isServerDerived(config.getCode(), gridKey, limitField);
        Map<String, BigDecimal> own = new java.util.LinkedHashMap<>();
        Map<String, BigDecimal> limits = new java.util.HashMap<>();
        Map<String, Integer> firstRow = new java.util.HashMap<>();
        for (int i = 0; i < rows.size(); i++) {
            String key = normalizeForUnique(rows.get(i).get(rowKey));
            BigDecimal qty = parseNumberOrNull(rows.get(i).get(fieldKey));
            if (key.isEmpty()) {
                continue;
            }
            own.merge(key, qty == null ? BigDecimal.ZERO : qty, BigDecimal::add);
            firstRow.putIfAbsent(key, i + 1);
            if (!limits.containsKey(key)) {
                storeLimit(limits, key, config, target, serverLimit, rows.get(i));
            }
        }
        for (Map.Entry<String, BigDecimal> e : own.entrySet()) {
            BigDecimal limit = limits.get(e.getKey());
            if (limit == null) {
                continue;
            }
            BigDecimal total = e.getValue().add(uniqueValueChecker.sumInOtherDocsInScope(requireScope(scope), gridKey,
                    fieldKey, rowKey, e.getKey(), scopeKey, scopeValue));
            if (total.compareTo(limit) > 0) {
                fail(isSeverityError(rule), rule,
                        gridCellLabel(config, config.fieldLabel(fieldKey), gridKey, firstRow.get(e.getKey())),
                        "tổng " + config.fieldLabel(fieldKey) + " trên các chứng từ cùng " + config.fieldLabel(scopeKey)
                                + " là " + total.stripTrailingZeros().toPlainString() + ", vượt "
                                + config.fieldLabel(limitField) + " " + limit.stripTrailingZeros().toPlainString());
            }
        }
    }

    private void storeLimit(Map<String, BigDecimal> limits, String key, DocTypeConfigDto config, SumTarget target,
                            boolean serverLimit, Map<String, String> row) {
        BigDecimal limit = parseNumberOrNull(serverLimit
                ? gridServerValues.valueFor(config.getCode(), target.gridKey(), target.limitField(), target.attrs(), row)
                : row.get(target.limitField()));
        if (limit != null) {
            limits.put(key, limit);
        }
    }

    private void checkGridRowsInScope(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey,
                                      Map.Entry<String, List<Map<String, String>>> gridEntry,
                                      DocUniqueValueChecker.UniqueScope scope, String scopeKey, String scopeValue) {
        boolean severityError = isSeverityError(rule);
        String gridKey = gridEntry.getKey();
        List<Map<String, String>> rows = gridEntry.getValue();
        Set<String> checked = new HashSet<>();
        for (int i = 0; i < rows.size(); i++) {
            String value = normalizeForUnique(rows.get(i).get(fieldKey));
            if (!value.isEmpty() && checked.add(value) && uniqueValueChecker.existsInOtherDocInScope(
                    requireScope(scope), gridKey, fieldKey, value, scopeKey, scopeValue)) {
                fail(severityError, rule,
                        gridCellLabel(config, config.fieldLabel(fieldKey), gridKey, i + 1),
                        "\"" + value + "\" đã tồn tại ở chứng từ khác cùng " + config.fieldLabel(scopeKey));
            }
        }
    }

    /** {@code RULE_PARAM} rỗng = chính field; ngược lại là danh sách FIELD_KEY ngăn cách bằng dấu phẩy. */
    private static List<String> uniqueKeys(DocFieldRuleConfigDto rule, String fieldKey) {
        String param = rule.getRuleParam();
        if (param == null || param.isBlank()) {
            return List.of(fieldKey);
        }
        return Arrays.stream(param.split(","))
                .map(String::trim)
                .filter(k -> !k.isEmpty())
                .toList();
    }

    private static String normalizeForUnique(String value) {
        return value == null ? "" : value.trim();
    }

    /**
     * So trùng với DB mà thiếu loại chứng từ / chiều thì phạm vi so bị nới ra toàn bảng — lỗi lập
     * trình ở nơi gọi, không được âm thầm bỏ qua.
     */
    private static DocUniqueValueChecker.UniqueScope requireScope(DocUniqueValueChecker.UniqueScope scope) {
        if (scope.docTypeCode() == null || scope.docTypeCode().isBlank()
                || scope.direction() == null || scope.direction().isBlank()) {
            throw new IllegalStateException("Thiếu docTypeCode/direction để kiểm tra UNIQUE: " + scope);
        }
        return scope;
    }

    private static boolean isSeverityError(DocFieldRuleConfigDto rule) {
        return !RuleSeverity.WARN.equalsIgnoreCase(rule.getSeverity());
    }

    // ==== áp 1 rule lên 1 giá trị (REQUIRED/MIN/MAX/MIN_LEN/MAX_LEN/REGEX/COMPARE) ====

    private void applyRule(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldLabel, String value,
                           String dataType, UnaryOperator<String> resolveCompareValue) {
        String ruleKind = rule.getRuleKind() == null ? "" : rule.getRuleKind().toUpperCase(Locale.ROOT);
        String reason;
        try {
            reason = ruleReason(config, rule, fieldLabel, value, dataType, resolveCompareValue, ruleKind);
        } catch (DocDateValues.InvalidDateException e) {
            // Ô ngày gõ tay sai dạng (vd 29/10/2026x) ⇒ báo lỗi nhập liệu 400, không để DateTimeParseException thành 500.
            // Giá trị hỏng có thể là của ô đem so (COMPARE) ⇒ nêu đúng nhãn ô đó, không nêu ô đang kiểm.
            throw new ValidationException(invalidDateLabel(config, rule, fieldLabel, value, e.getValue())
                    + " không đúng định dạng ngày (dd/mm/yyyy hoặc dd/mm/yyyy hh:mm): " + e.getValue());
        } catch (InvalidNumberException e) {
            // Ô số gõ chữ (gọi API trực tiếp) ⇒ báo lỗi nhập liệu theo nhãn ô, không để NumberFormatException tiếng Anh lọt ra.
            throw new ValidationException(invalidNumberLabel(config, rule, fieldLabel, value, e.getValue()) + " phải là số");
        }
        if (reason != null) {
            String[] args = FieldRuleKind.COMPARE.equals(ruleKind)
                    ? compareMessageArgs(config, rule, value, resolveCompareValue) : new String[0];
            failWithValues(isSeverityError(rule), rule, fieldLabel, reason, resolveCompareValue, args);
        }
    }

    /**
     * Tham số câu báo lỗi COMPARE (MSG_KEY): {@code {1}} = giá trị ô đang kiểm, {@code {2}} = nhãn ô đem so,
     * {@code {3}} = giá trị ô đem so ({@code {0}} = nhãn ô đang kiểm như mọi luật) — vd "nêu cả hai số" của PNK 12a/12b chỉ
     * cần cấu hình câu, không viết riêng cho chứng từ nào.
     */
    private static String[] compareMessageArgs(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String value,
                                               UnaryOperator<String> resolveCompareValue) {
        String other = resolveCompareValue.apply(rule.getCompareField());
        String otherLabel = config.fieldLabel(rule.getCompareField());
        return new String[]{displayValue(value), otherLabel == null ? rule.getCompareField() : otherLabel,
                displayValue(other)};
    }

    /** Số bỏ số 0 thừa sau dấu thập phân (80.00 ⇒ 80); giá trị khác giữ nguyên. */
    private static String displayValue(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        return isNumeric(text) ? new BigDecimal(text).stripTrailingZeros().toPlainString() : text;
    }

    /** Nhãn ô mang giá trị ngày hỏng: ô đang kiểm, hoặc ô đem so của luật COMPARE khi giá trị hỏng không phải của ô này. */
    private static String invalidDateLabel(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldLabel,
                                           String value, String invalidValue) {
        String own = value == null ? "" : value.trim();
        if (own.equals(invalidValue) || rule.getCompareField() == null) {
            return fieldLabel;
        }
        String other = config.fieldLabel(rule.getCompareField());
        return other == null || other.isBlank() ? fieldLabel : other;
    }

    /**
     * Nhãn ô mang giá trị không phải số: ô đang kiểm, hoặc ô đem so của luật COMPARE. Giá trị hỏng là ngưỡng MIN/MAX do
     * cấu hình khai sai (không phải do người nhập) ⇒ ném lại để lộ lỗi cấu hình thay vì đổ lỗi cho người dùng.
     */
    private static String invalidNumberLabel(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldLabel,
                                             String value, String invalidValue) {
        if ((value == null ? "" : value.trim()).equals(invalidValue.trim())) {
            return fieldLabel;
        }
        String other = rule.getCompareField() == null ? null : config.fieldLabel(rule.getCompareField());
        if (other == null || other.isBlank()) {
            throw new IllegalStateException("Ngưỡng số của luật không phải số: " + invalidValue);
        }
        return other;
    }

    private String ruleReason(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldLabel, String value,
                              String dataType, UnaryOperator<String> resolveCompareValue, String ruleKind) {
        return switch (ruleKind) {
            case FieldRuleKind.REQUIRED -> isBlank(value) ? "không được để trống" : null;
            case FieldRuleKind.MIN_LEN -> minLenViolation(rule.getRuleParam(), value);
            case FieldRuleKind.MAX_LEN -> maxLenViolation(rule.getRuleParam(), value);
            case FieldRuleKind.REGEX -> regexViolation(rule.getRuleParam(), value);
            case FieldRuleKind.MIN -> minViolation(rule.getRuleParam(), value, dataType);
            case FieldRuleKind.MAX -> maxViolation(rule.getRuleParam(), value, dataType);
            case FieldRuleKind.COMPARE -> compareViolation(config, rule, value, dataType, resolveCompareValue);
            default -> {
                log.warn("Bỏ qua rule không rõ ruleKind={} cho field={}", rule.getRuleKind(), fieldLabel);
                yield null;
            }
        };
    }

    // Mỗi hàm *Violation trả lý do vi phạm, null = đạt

    private static String minLenViolation(String param, String value) {
        if (isBlank(value) || param == null || value.length() >= parseIntSafe(param)) {
            return null;
        }
        return "phải có ít nhất " + param + " ký tự";
    }

    private static String maxLenViolation(String param, String value) {
        if (isBlank(value) || param == null || value.length() <= parseIntSafe(param)) {
            return null;
        }
        return "không được dài quá " + param + " ký tự";
    }

    private static String regexViolation(String param, String value) {
        if (isBlank(value) || param == null || Pattern.matches(param, value)) {
            return null;
        }
        return "không đúng định dạng, vui lòng kiểm tra lại";
    }

    private String minViolation(String param, String value, String dataType) {
        boolean isDate = FieldDataType.DATE.equalsIgnoreCase(dataType);
        String bound = boundOf(param, isDate);
        if (isBlank(value) || bound == null || compare(value, bound, dataType) >= 0) {
            return null;
        }
        return (isDate ? "không được trước " : "không được nhỏ hơn ") + boundText(param, bound, isDate);
    }

    private String maxViolation(String param, String value, String dataType) {
        boolean isDate = FieldDataType.DATE.equalsIgnoreCase(dataType);
        String bound = boundOf(param, isDate);
        if (isBlank(value) || bound == null || compare(value, bound, dataType) <= 0) {
            return null;
        }
        return (isDate ? "không được sau " : "không được lớn hơn ") + boundText(param, bound, isDate);
    }

    private String compareViolation(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String value,
                                    String dataType, UnaryOperator<String> resolveCompareValue) {
        if (isBlank(value) || rule.getCompareField() == null || rule.getCompareOp() == null) {
            return null;
        }
        String otherValue = resolveCompareValue.apply(rule.getCompareField());
        if (isBlank(otherValue) || compareOk(value, otherValue, dataType, rule.getCompareOp())) {
            return null;
        }
        boolean isDate = FieldDataType.DATE.equalsIgnoreCase(dataType);
        return "phải " + compareOpText(rule.getCompareOp(), isDate) + " " + config.fieldLabel(rule.getCompareField());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    /**
     * Ngưỡng MIN/MAX; với ngày, {@code TODAY} = ngày hiện tại (vd Ngày lập ≤ hôm nay), {@code TODAY-2} = hôm nay lùi
     * 2 ngày (vd Ngày nhập kho PNK lùi tối đa 2 ngày — phieu-nhap-kho.md).
     */
    private static String boundOf(String param, boolean isDate) {
        if (param == null || param.isBlank()) {
            return null;
        }
        LocalDate relative = isDate ? todayRelative(param) : null;
        return relative != null ? relative.toString() : param.trim();
    }

    /** Ngày tương đối với hôm nay theo {@link #TODAY_OFFSET_PATTERN}; {@code null} khi không phải dạng đó. */
    private static LocalDate todayRelative(String param) {
        Matcher matcher = TODAY_OFFSET_PATTERN.matcher(param.trim());
        if (!matcher.matches()) {
            return null;
        }
        LocalDate today = LocalDate.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        if (matcher.group(1) == null) {
            return today;
        }
        long days = Long.parseLong(matcher.group(2));
        return "-".equals(matcher.group(1)) ? today.minusDays(days) : today.plusDays(days);
    }

    private static String boundText(String param, String bound, boolean isDate) {
        if (!isDate) {
            return bound;
        }
        String date = LocalDate.parse(bound).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        return TODAY.equalsIgnoreCase(param.trim()) ? "ngày hiện tại (" + date + ")" : "ngày " + date;
    }

    /** Diễn đạt {@code COMPARE_OP} thành lời; với ngày dùng trước/sau thay cho nhỏ/lớn hơn. */
    private static String compareOpText(String op, boolean isDate) {
        return switch (op.toUpperCase(Locale.ROOT)) {
            case FieldCompareOp.GT, ">" -> isDate ? "sau" : "lớn hơn";
            case FieldCompareOp.GTE, ">=" -> isDate ? "bằng hoặc sau" : "lớn hơn hoặc bằng";
            case FieldCompareOp.LT, "<" -> isDate ? "trước" : "nhỏ hơn";
            case FieldCompareOp.LTE, "<=" -> isDate ? "bằng hoặc trước" : "nhỏ hơn hoặc bằng";
            case FieldCompareOp.EQ, "==", "=" -> "bằng";
            case FieldCompareOp.NE, "!=", "<>" -> "khác";
            default -> "phù hợp với";
        };
    }

    // ==== RULE_KIND=EXPR: <FIELD_KEY> = <HÀM>(...) — xem javadoc lớp ====

    private void evalExprRule(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey, String leftValue,
                              Map<String, List<Map<String, String>>> gridAttrs) {
        String expr = rule.getRuleParam();
        if (expr == null || expr.isBlank()) {
            log.warn("Rule EXPR thiếu RULE_PARAM cho field={}", fieldKey);
            return;
        }
        // Dạng so ngưỡng: <HÀM>(...) <op> <số>, vd COUNT_DISTINCT(GOODS.GOODS_NAME) <= 1 (mỗi lệnh một tên hàng)
        Matcher bound = AGGREGATE_BOUND_PATTERN.matcher(expr.trim());
        if (bound.matches()) {
            evalAggregateBound(config, rule, bound.group(1).trim(), bound.group(2), new BigDecimal(bound.group(3)),
                    gridAttrs);
            return;
        }
        Matcher compare = FIELD_COMPARE_PATTERN.matcher(expr.trim());
        if (compare.matches()) {
            evalFieldCompare(config, rule, fieldKey, leftValue, compare.group(2), compare.group(3).trim(), gridAttrs);
            return;
        }
        int eq = expr.indexOf('=');
        if (eq < 0) {
            log.warn("Rule EXPR không đúng cú pháp <FIELD_KEY> = <HÀM>(...): {}", expr);
            return;
        }
        String rightExpr = expr.substring(eq + 1).trim();
        BigDecimal computed = evalAggregateFunction(rightExpr, gridAttrs);
        if (computed == null) {
            log.warn("Không tính được vế phải của EXPR (hàm lạ, hoặc không phải ROW_COUNT/SUM/COUNT_DISTINCT): {}", expr);
            return;
        }
        BigDecimal actual = parseNumberOrNull(leftValue);
        boolean severityError = !RuleSeverity.WARN.equalsIgnoreCase(rule.getSeverity());
        if (actual == null || actual.compareTo(computed) != 0) {
            fail(severityError, rule, config.fieldLabel(fieldKey),
                    "phải bằng " + computed.toPlainString() + " (" + describeAggregate(config, rightExpr) + ")");
        }
    }

    /** {@code <FIELD_KEY> <op> <HÀM>(...)}: giá trị trường so với hàm tính trên lưới; trường trống thì bỏ qua (REQUIRED lo). */
    private void evalFieldCompare(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String fieldKey, String leftValue,
                                  String op, String rightExpr, Map<String, List<Map<String, String>>> gridAttrs) {
        BigDecimal computed = evalAggregateSum(rightExpr, gridAttrs);
        BigDecimal actual = parseNumberOrNull(leftValue);
        if (computed == null) {
            log.warn("Không tính được vế phải của EXPR (không phải ROW_COUNT/SUM/COUNT_DISTINCT): {}", rightExpr);
            return;
        }
        if (actual == null) {
            return;
        }
        int c = actual.compareTo(computed);
        boolean ok = switch (op) {
            case "<=" -> c <= 0;
            case ">=" -> c >= 0;
            case "<" -> c < 0;
            default -> c > 0;
        };
        if (!ok) {
            String what = AGGREGATE_TERM_PATTERN.matcher(rightExpr).results()
                    .map(term -> describeAggregate(config, term.group()))
                    .collect(Collectors.joining(" + "));
            fail(!RuleSeverity.WARN.equalsIgnoreCase(rule.getSeverity()), rule, config.fieldLabel(fieldKey),
                    "(" + actual.toPlainString() + ") phải " + compareOpText(op, false) + " " + computed.toPlainString()
                            + " (" + what + ")");
        }
    }

    /**
     * Diễn đạt vế phải của EXPR thành lời để người dùng biết con số được tính từ đâu, vd
     * {@code SUM(GOODS.QTY)} → "tổng Số lượng trong bảng Danh sách hàng". Chỉ gọi sau khi
     * {@link #evalAggregateFunction} đã tính được, tức biểu thức chắc chắn đúng cú pháp.
     */
    private static String describeAggregate(DocTypeConfigDto config, String expr) {
        Matcher m = FUNCTION_PATTERN.matcher(expr);
        if (!m.matches()) {
            return expr;
        }
        String func = m.group(1);
        String arg = m.group(2).trim();
        if (ExprAggregateFunction.ROW_COUNT.equals(func)) {
            return "số dòng của bảng " + config.gridName(arg);
        }
        int dot = arg.indexOf('.');
        String gridName = config.gridName(arg.substring(0, dot).trim());
        String colLabel = config.fieldLabel(arg.substring(dot + 1).trim());
        return ExprAggregateFunction.SUM.equals(func)
                ? "tổng " + colLabel + " trong bảng " + gridName
                : "số " + colLabel + " khác nhau trong bảng " + gridName;
    }

    private void evalAggregateBound(DocTypeConfigDto config, DocFieldRuleConfigDto rule, String aggregate, String op,
                                    BigDecimal limit, Map<String, List<Map<String, String>>> gridAttrs) {
        BigDecimal computed = evalAggregateSum(aggregate, gridAttrs);
        if (computed == null) {
            log.warn("Không tính được vế trái của EXPR (không phải ROW_COUNT/SUM/COUNT_DISTINCT): {}", aggregate);
            return;
        }
        int c = computed.compareTo(limit);
        boolean ok = switch (op) {
            case "<=" -> c <= 0;
            case ">=" -> c >= 0;
            case "<" -> c < 0;
            case ">" -> c > 0;
            case "!=", "<>" -> c != 0;
            default -> c == 0;
        };
        if (!ok) {
            String what = AGGREGATE_TERM_PATTERN.matcher(aggregate).results()
                    .map(term -> describeAggregate(config, term.group()))
                    .collect(Collectors.joining(" + "));
            fail(!RuleSeverity.WARN.equalsIgnoreCase(rule.getSeverity()), rule,
                    Character.toUpperCase(what.charAt(0)) + what.substring(1),
                    "phải " + compareOpText(op, false) + " " + limit.toPlainString()
                            + " (hiện là " + computed.toPlainString() + ")");
        }
    }

    /** Tổng các hàm cộng nhau ({@code A(...) + B(...)}); null khi một hàm không đúng dạng. Một hàm = chính giá trị của hàm đó. */
    private static BigDecimal evalAggregateSum(String expr, Map<String, List<Map<String, String>>> gridAttrs) {
        BigDecimal total = BigDecimal.ZERO;
        Matcher term = AGGREGATE_TERM_PATTERN.matcher(expr);
        while (term.find()) {
            BigDecimal value = evalAggregateFunction(term.group(), gridAttrs);
            if (value == null) {
                return null;
            }
            total = total.add(value);
        }
        return total;
    }

    /**
     * {@code ROW_COUNT(<GRID_KEY>)} · {@code SUM(<GRID_KEY>.<FIELD_KEY>)} · {@code COUNT_DISTINCT(<GRID_KEY>.<FIELD_KEY>)};
     * null khi biểu thức không đúng dạng. Dùng chung cho luật EXPR và trường tổng BE tính lại khi lưu.
     */
    public static BigDecimal evalAggregateFunction(String expr, Map<String, List<Map<String, String>>> gridAttrs) {
        Matcher m = FUNCTION_PATTERN.matcher(expr);
        if (!m.matches()) {
            return null;
        }
        String func = m.group(1);
        String arg = m.group(2).trim();

        if (ExprAggregateFunction.ROW_COUNT.equals(func)) {
            List<Map<String, String>> rows = gridAttrs.get(arg);
            return BigDecimal.valueOf(rows == null ? 0 : rows.size());
        }

        int dot = arg.indexOf('.');
        if (dot < 0) {
            return null;
        }
        String gridKey = arg.substring(0, dot).trim();
        String colKey = arg.substring(dot + 1).trim();
        List<Map<String, String>> rows = gridAttrs.getOrDefault(gridKey, List.of());

        if (ExprAggregateFunction.SUM.equals(func)) {
            BigDecimal sum = BigDecimal.ZERO;
            for (Map<String, String> row : rows) {
                BigDecimal v = parseNumberOrNull(row.get(colKey));
                if (v != null) {
                    sum = sum.add(v);
                }
            }
            return sum;
        }
        if (ExprAggregateFunction.COUNT_DISTINCT.equals(func)) {
            // Ô trống không tính là một giá trị (cùng FE): dòng chưa chọn hàng không thành "tên hàng thứ hai"
            long distinct = rows.stream()
                    .map(row -> row.get(colKey))
                    .filter(v -> v != null && !v.isBlank())
                    .map(String::trim)
                    .distinct()
                    .count();
            return BigDecimal.valueOf(distinct);
        }
        return null;
    }

    /**
     * APPLY_WHEN của cột LƯỚI không nhắc STEP: chưa hỗ trợ tra ô đầu form từ ngữ cảnh dòng lưới — LUÔN áp dụng, kèm
     * log, an toàn hơn bỏ qua (FE {@code doc-field-rule.util.ts} cũng luôn áp luật lưới).
     */
    private static boolean gridApplyWhenMatches(DocFieldRuleConfigDto rule) {
        String expr = rule.getApplyWhen();
        if (expr != null && !expr.isBlank()) {
            log.warn("APPLY_WHEN trên field lưới chưa hỗ trợ đầy đủ, luôn áp dụng: {}", expr);
        }
        return true;
    }

    private void fail(boolean severityError, DocFieldRuleConfigDto rule, String fieldLabel, String defaultReason,
                      String... args) {
        failWithValues(severityError, rule, fieldLabel, defaultReason, key -> null, args);
    }

    /**
     * Như {@link #fail}, thêm {@code {FIELD_KEY}} (chữ hoa) trong câu báo thay bằng giá trị ô đó — ô đầu form, hoặc cột
     * cùng dòng với luật lưới (vd PKNCL "Chưa có bộ chỉ tiêu hiệu lực cho {GOODS_NAME}."). Cùng cách FE
     * {@code fillFieldTokens}.
     */
    private void failWithValues(boolean severityError, DocFieldRuleConfigDto rule, String fieldLabel,
                                String defaultReason, UnaryOperator<String> values, String... args) {
        String message = ruleMessage(rule.getMsgKey(), fieldLabel, args);
        if (message != null) {
            message = fillFieldTokens(message, values);
        }
        if (message == null) {
            message = fieldLabel + " " + defaultReason;
        }
        if (severityError) {
            throw new ValidationException(message);
        }
        log.warn("Cảnh báo validate (severity=WARN): {}", message);
    }

    /**
     * MSG_KEY của luật dịch ở service này; khoá không có trong messages (vd {@code validation.required} mặc định của
     * màn cấu hình bên category-service — trả nguyên khoá do useCodeAsDefaultMessage) ⇒ null để báo theo tên trường.
     * MSG_KEY có khoảng trắng là câu nguyên văn, {@code {0}} thay bằng nhãn trường, {@code {1}}… bằng {@code args} của luật
     * (COMPARE: xem {@link #compareMessageArgs}).
     */
    static String fillFieldTokens(String text, UnaryOperator<String> values) {
        Matcher m = FIELD_TOKEN.matcher(text);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String value = values.apply(m.group(1));
            m.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : value.trim()));
        }
        return m.appendTail(out).toString();
    }

    private String ruleMessage(String msgKey, String fieldLabel, String... args) {
        if (msgKey == null || msgKey.isBlank()) {
            return null;
        }
        String key = msgKey.trim();
        // Có khoảng trắng ⇒ không phải khoá i18n mà là câu thông báo nguyên văn; {0} = nhãn trường
        if (key.chars().anyMatch(Character::isWhitespace)) {
            String text = key.replace("{0}", fieldLabel == null ? "" : fieldLabel);
            for (int i = 0; i < args.length; i++) {
                text = text.replace("{" + (i + 1) + "}", args[i] == null ? "" : args[i]);
            }
            return text;
        }
        Object[] params = new Object[args.length + 1];
        params[0] = fieldLabel;
        System.arraycopy(args, 0, params, 1, args.length);
        String message = messageHelper.getMessage(key, params);
        return message == null || message.isBlank() || message.equals(msgKey.trim()) ? null : message;
    }

    // ==== ép kiểu + so sánh theo DATA_TYPE ====

    private int compare(String a, String b, String dataType) {
        if (FieldDataType.DATE.equalsIgnoreCase(dataType)) {
            return DocDateValues.compare(a, b);
        }
        if (FieldDataType.NUMBER.equalsIgnoreCase(dataType) || isNumeric(a)) {
            return toNumber(a).compareTo(toNumber(b));
        }
        return a.compareTo(b);
    }

    /**
     * {@code COMPARE_OP} theo đúng DDL (`ddl-va-erd.md` §DOC_FIELD_RULE) là {@code GT|GTE|LT|LTE|
     * EQ|NE} — KHÔNG phải ký hiệu toán học {@code >/</==}. Nhận thêm ký hiệu cho khoan dung khi
     * test tay/nhập liệu ngoài, nhưng giá trị đúng chuẩn để lưu ở category-service là chữ.
     */
    private boolean compareOk(String a, String b, String dataType, String op) {
        int cmp = compare(a, b, dataType);
        return switch (op == null ? "" : op.toUpperCase(Locale.ROOT)) {
            case FieldCompareOp.GT, ">" -> cmp > 0;
            case FieldCompareOp.GTE, ">=" -> cmp >= 0;
            case FieldCompareOp.LT, "<" -> cmp < 0;
            case FieldCompareOp.LTE, "<=" -> cmp <= 0;
            case FieldCompareOp.EQ, "==", "=" -> cmp == 0;
            case FieldCompareOp.NE, "!=", "<>" -> cmp != 0;
            default -> {
                log.warn("compareOp không nhận diện được: {}", op);
                yield true;
            }
        };
    }

    private static boolean isNumeric(String s) {
        try {
            new BigDecimal(s);
            return true;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** Không phải số ⇒ {@link InvalidNumberException} (applyRule đổi thành câu tiếng Việt theo nhãn ô). */
    private static BigDecimal toNumber(String s) {
        try {
            return new BigDecimal(s.trim());
        } catch (NumberFormatException e) {
            throw new InvalidNumberException(s);
        }
    }

    /** Giá trị ô kiểu số không đọc được. */
    static final class InvalidNumberException extends RuntimeException {
        private final String value;

        InvalidNumberException(String value) {
            super("Giá trị không phải số: " + value);
            this.value = value;
        }

        String getValue() {
            return value;
        }
    }

    private static BigDecimal parseNumberOrNull(String s) {
        if (s == null || s.isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(s.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int parseIntSafe(String s) {
        try {
            return Integer.parseInt(s.trim());
        } catch (NumberFormatException e) {
            return Integer.MAX_VALUE;
        }
    }

    /** {@code FIELD_KEY} → {@code DATA_TYPE} (tra {@code DOC_FIELD_KEY}), phủ cả field đầu form lẫn cột lưới. */
    private static Map<String, String> buildDataTypeIndex(DocTypeConfigDto config) {
        return config.getDataTypeByFieldKey() != null ? config.getDataTypeByFieldKey() : Map.of();
    }

    private static Set<String> buildHeaderFieldKeySet(DocTypeConfigDto config) {
        Set<String> set = new HashSet<>();
        if (config.getFields() != null) {
            config.getFields().forEach(f -> set.add(f.getFieldKey()));
        }
        return set;
    }

    private static Set<String> buildGridFieldKeySet(DocTypeConfigDto config) {
        Set<String> set = new HashSet<>();
        if (config.getGrids() != null) {
            config.getGrids().forEach(grid -> {
                if (grid.getCols() != null) {
                    set.addAll(grid.getCols());
                }
            });
        }
        return set;
    }
}
