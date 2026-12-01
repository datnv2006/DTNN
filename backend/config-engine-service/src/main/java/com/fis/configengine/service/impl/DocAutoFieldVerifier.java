package com.fis.configengine.service.impl;

import com.business.common.constants.DocContextKeys;
import com.fis.common.util.ValidationUtils;
import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.dto.DocFieldOptionDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.entity.DocFieldKey;
import com.fis.configengine.entity.DocTypeField;
import com.fis.configengine.repository.DocFieldKeyRepository;
import com.fis.configengine.repository.DocTypeFieldRepository;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.service.DocFieldOptionService;
import com.fis.configengine.service.DocTypeConfigService;
import com.fis.configengine.service.validation.CategoryCodesResolver;
import com.fis.configengine.service.validation.VisibleWhenEvaluator;
import com.fis.configengine.service.validation.DocFieldExpressionEvaluator;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Ô tự động (WIDGET = LABEL, nguồn SQL) FE tự điền theo ô cha (DEPENDS_ON): BE chạy lại câu nguồn với giá trị ô cha
 * gửi lên và đối chiếu giá trị ô con — lệch (sửa request, FE chưa kịp điền lại sau khi đổi ô cha…) thì chặn lưu,
 * transaction lưu rollback. Tham số giống hệt FE: ô cha của form / của dòng lưới + ngữ cảnh menu.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DocAutoFieldVerifier {

    private static final String WIDGET_LABEL = "LABEL";
    private static final String SOURCE_SQL = "SQL";
    private static final String FORM_MODE = DocContextKeys.FORM_MODE;

    private final DocTypeRepository docTypeRepository;
    private final DocTypeFieldRepository docTypeFieldRepository;
    private final DocFieldKeyRepository docFieldKeyRepository;
    private final DocFieldOptionService optionService;
    private final DocTypeConfigService docTypeConfigService;
    private final MessageHelper messageHelper;

    /** Ngữ cảnh chuẩn FE gửi kèm khi lấy danh sách chọn — dựng lại từ payload lưu. */
    public static Map<String, String> context(String direction, String method, String menuCode, String categoryCode,
                                              boolean editing) {
        Map<String, String> ctx = new HashMap<>();
        putIfPresent(ctx, DocContextKeys.DIRECTION, direction == null ? null : direction.toUpperCase(Locale.ROOT));
        putIfPresent(ctx, DocContextKeys.METHOD, method);
        putIfPresent(ctx, DocContextKeys.MENU_CODE, menuCode);
        // Cùng bộ khoá FE: mã nhóm + danh sách mã loại hàng của nhóm (BE tự tra AP_DOMAIN, không tin client)
        putIfPresent(ctx, DocFieldExpressionEvaluator.CATEGORY_CODE, categoryCode);
        putIfPresent(ctx, DocFieldExpressionEvaluator.CATEGORY_CODES,
                CategoryCodesResolver.codesTextOf(menuCode, categoryCode));
        ctx.put(FORM_MODE, editing ? "EDIT" : "CREATE");
        return ctx;
    }

    /**
     * @param attrs     ô đầu form (bản gộp khi sửa) — vừa là ô bị kiểm vừa là nguồn ô cha
     * @param gridAttrs dòng lưới gửi lên; lưới không gửi thì không kiểm
     */
    public void verify(String docTypeCode, Map<String, String> context, Map<String, String> attrs,
                       Map<String, List<Map<String, String>>> gridAttrs) {
        if (ValidationUtils.isBlank(docTypeCode)) {
            return;
        }
        List<DocTypeField> fields = docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(t -> docTypeFieldRepository.findByDocTypeId(t.getDocTypeId()))
                .orElse(List.of()).stream()
                .filter(f -> AppConstants.Status.isActive(f.getStatus()))
                .toList();
        List<DocTypeField> autoFields = fields.stream()
                // Mặc định từ nguồn chỉ áp khi tạo mới; khi sửa, nguồn theo userLogin không được kiểm lại snapshot cũ.
                .filter(f -> !"EDIT".equalsIgnoreCase(context.get(FORM_MODE))
                        || !DocFieldExpressionEvaluator.isSourceDefault(f.getDefaultExpr()))
                .filter(f -> (WIDGET_LABEL.equalsIgnoreCase(f.getWidget()) || "TREESELECT".equalsIgnoreCase(f.getWidget()))
                        && !parseKeys(f.getDependsOn()).isEmpty())
                .toList();
        if (autoFields.isEmpty()) {
            return;
        }
        Map<String, DocFieldKey> keyInfos = docFieldKeyRepository.findByFieldKeyIn(
                        autoFields.stream().map(DocTypeField::getFieldKey).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(DocFieldKey::getFieldKey, k -> k, (a, b) -> a));
        DocTypeConfigDto config = docTypeConfigService.fetch(docTypeCode);
        Map<String, String> header = attrs == null ? Map.of() : attrs;
        Map<String, String> visibleCtx = new HashMap<>(context);
        visibleCtx.putAll(header);
        VerifyContext ctx = new VerifyContext(docTypeCode, config, fields, header, context, visibleCtx, new HashMap<>());

        for (DocTypeField f : autoFields) {
            if (SOURCE_SQL.equalsIgnoreCase(sourceKind(f, keyInfos.get(f.getFieldKey())))) {
                verifyField(ctx, f, gridAttrs);
            }
        }
    }

    /**
     * Nhân bản: ô tự động lấy theo nguồn (LABEL/TREESELECT nguồn SQL có ô cha) KHÔNG giữ giá trị chụp của bản gốc mà làm
     * như FE khi mở form — giá trị cũ còn nằm trong danh sách nguồn hiện tại thì giữ; không còn thì lấy lựa chọn duy nhất,
     * nhiều/không có lựa chọn thì để trống cho người dùng chọn lại. Trước đây bản sao mang nguyên giá trị cũ (vd Tích lượng
     * kho còn lại đã đổi sau khi nhập thêm hàng) rồi bị chính {@link #verify} chặn "không khớp với dữ liệu theo …" (T-107
     * C-G13). Ô xử lý theo thứ tự hiển thị, đầu form trước lưới, để ô con đọc giá trị ô cha đã làm mới. Động theo cấu hình
     * DOC_TYPE_FIELD — không nêu loại chứng từ / ô nào.
     *
     * @param context ngữ cảnh như {@link #context} (chế độ tạo mới)
     */
    public void refreshForClone(String docTypeCode, Map<String, String> context,
                                com.fis.configengine.dto.DocHeaderDto copy) {
        if (ValidationUtils.isBlank(docTypeCode) || copy == null) {
            return;
        }
        List<DocTypeField> fields = docTypeRepository.findByCodeIgnoreCase(docTypeCode.trim())
                .map(t -> docTypeFieldRepository.findByDocTypeId(t.getDocTypeId()))
                .orElse(List.of()).stream()
                .filter(f -> AppConstants.Status.isActive(f.getStatus()))
                .toList();
        List<DocTypeField> autoFields = fields.stream()
                .filter(f -> (WIDGET_LABEL.equalsIgnoreCase(f.getWidget()) || "TREESELECT".equalsIgnoreCase(f.getWidget()))
                        && !parseKeys(f.getDependsOn()).isEmpty())
                .sorted(java.util.Comparator.comparing((DocTypeField f) -> f.getGridKey() != null)
                        .thenComparing(f -> f.getSortOrder() == null ? Integer.MAX_VALUE : f.getSortOrder()))
                .toList();
        if (autoFields.isEmpty()) {
            return;
        }
        Map<String, DocFieldKey> keyInfos = docFieldKeyRepository.findByFieldKeyIn(
                        autoFields.stream().map(DocTypeField::getFieldKey).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(DocFieldKey::getFieldKey, k -> k, (a, b) -> a));
        Map<String, String> header = copyAttrs(copy);
        Map<String, List<Map<String, String>>> grids = copyGridAttrs(copy);
        Map<String, String> visibleCtx = new HashMap<>(context);
        visibleCtx.putAll(header);
        VerifyContext ctx = new VerifyContext(docTypeCode, docTypeConfigService.fetch(docTypeCode), fields, header,
                context, visibleCtx, new HashMap<>());
        for (DocTypeField f : autoFields) {
            refreshAutoField(ctx, f, keyInfos.get(f.getFieldKey()), header, grids);
        }
        copy.setAttrs(header);
        copy.setGridAttrs(grids);
    }

    private static Map<String, String> copyAttrs(com.fis.configengine.dto.DocHeaderDto copy) {
        return copy.getAttrs() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(copy.getAttrs());
    }

    /** Sao chép sâu 2 tầng (lưới → dòng) để làm mới ô không ghi ngược vào bản gốc; giữ nguyên null của lưới/dòng. */
    private static Map<String, List<Map<String, String>>> copyGridAttrs(com.fis.configengine.dto.DocHeaderDto copy) {
        Map<String, List<Map<String, String>>> grids = new LinkedHashMap<>();
        if (copy.getGridAttrs() != null) {
            copy.getGridAttrs().forEach((k, rows) -> grids.put(k, rows == null ? null : copyRows(rows)));
        }
        return grids;
    }

    private static List<Map<String, String>> copyRows(List<Map<String, String>> rows) {
        return rows.stream().map(DocAutoFieldVerifier::copyRow).toList();
    }

    private static Map<String, String> copyRow(Map<String, String> row) {
        return row == null ? null : new LinkedHashMap<>(row);
    }

    /** Làm mới 1 ô tự động nguồn SQL: đầu form thì 1 lần, trong lưới thì từng dòng. */
    private void refreshAutoField(VerifyContext ctx, DocTypeField f, DocFieldKey keyInfo, Map<String, String> header,
                                  Map<String, List<Map<String, String>>> grids) {
        if (!SOURCE_SQL.equalsIgnoreCase(sourceKind(f, keyInfo))) {
            return;
        }
        if (f.getGridKey() == null) {
            refreshCell(ctx, f, header, null);
            return;
        }
        for (Map<String, String> row : rowsOf(grids, f.getGridKey())) {
            if (row != null) {
                refreshCell(ctx, f, row, row);
            }
        }
    }

    /** Làm mới 1 ô (đầu form: {@code target} = header, {@code row} null; lưới: cả hai là dòng). */
    private void refreshCell(VerifyContext ctx, DocTypeField f, Map<String, String> target, Map<String, String> row) {
        String value = target.get(f.getFieldKey());
        if (ValidationUtils.isBlank(value)) {
            return;
        }
        Map<String, String> params = new LinkedHashMap<>();
        for (String p : parseKeys(f.getDependsOn())) {
            String v = parentValue(ctx, row, p);
            if (!ValidationUtils.isBlank(v)) {
                params.put(p, v.trim());
            } else if (isOptional(f.getDependsOn(), p)) {
                params.put(p, null);
            } else if (DocContextKeys.contains(p) || parentHidden(ctx.fields(), f, p, ctx.visibleCtx())) {
                return; // không dựng lại được tham số như FE ⇒ giữ nguyên, verify cũng bỏ qua ô này
            } else {
                target.put(f.getFieldKey(), ""); // ô cha trống ⇒ FE xoá ô con
                return;
            }
        }
        String cacheKey = f.getGridKey() + "|" + f.getFieldKey() + "|" + params;
        List<DocFieldOptionDto> options = ctx.cache().computeIfAbsent(cacheKey,
                k -> optionService.getOptions(ctx.docTypeCode(), f.getFieldKey(), f.getGridKey(), params));
        if (options.size() >= DocFieldOptionService.maxRowsFor(f)) {
            return;
        }
        boolean tree = "TREESELECT".equalsIgnoreCase(f.getWidget());
        List<DocFieldOptionDto> choices = options.stream()
                .filter(o -> o.getValue() != null && (!tree || !Boolean.FALSE.equals(o.getSelectable())))
                .toList();
        if (choices.stream().anyMatch(o -> sameValue(o.getValue(), value))) {
            return;
        }
        String refreshed = choices.size() == 1 ? choices.get(0).getValue() : "";
        log.info("Nhân bản {}: ô tự động {} \"{}\" không còn khớp nguồn ⇒ \"{}\"", ctx.docTypeCode(), f.getFieldKey(),
                value, refreshed);
        target.put(f.getFieldKey(), refreshed);
    }

    /** Dữ liệu chung của một lượt kiểm; {@code cache} = danh sách chọn đã lấy theo ô + tham số. */
    private record VerifyContext(String docTypeCode, DocTypeConfigDto config, List<DocTypeField> fields,
                                 Map<String, String> header, Map<String, String> context,
                                 Map<String, String> visibleCtx, Map<String, List<DocFieldOptionDto>> cache) {
    }

    private void verifyField(VerifyContext ctx, DocTypeField f, Map<String, List<Map<String, String>>> gridAttrs) {
        DocTypeConfigDto config = ctx.config();
        if (f.getGridKey() == null) {
            check(ctx, f, ctx.header().get(f.getFieldKey()), null, config.fieldLabel(f.getFieldKey()));
            return;
        }
        List<Map<String, String>> rows = rowsOf(gridAttrs, f.getGridKey());
        for (int i = 0; i < rows.size(); i++) {
            Map<String, String> row = rows.get(i);
            String label = config.fieldLabel(f.getFieldKey()) + " (bảng " + config.gridName(f.getGridKey())
                    + ", dòng " + (i + 1) + ")";
            check(ctx, f, row.get(f.getFieldKey()), row, label);
        }
    }

    private void check(VerifyContext ctx, DocTypeField f, String value, Map<String, String> row, String label) {
        if (ValidationUtils.isBlank(value)) {
            return; // ô trống / đang ẩn (FE gửi '') — luật REQUIRED lo phần bắt buộc
        }
        List<String> parents = parseKeys(f.getDependsOn());
        String parentLabels = parents.stream().map(ctx.config()::fieldLabel).collect(Collectors.joining(" + "));
        Map<String, String> params = new LinkedHashMap<>();
        for (String p : parents) {
            String v = parentValue(ctx, row, p);
            if (!ValidationUtils.isBlank(v)) {
                params.put(p, v.trim());
            } else if (isOptional(f.getDependsOn(), p)) {
                params.put(p, null);
            } else if (DocContextKeys.contains(p) // ngữ cảnh FE tự thêm vào tham số; BE không có đủ thì không kiểm
                    || parentHidden(ctx.fields(), f, p, ctx.visibleCtx())) {
                return; // không dựng lại được đúng tham số như FE ⇒ không kết luận
            } else {
                // Ô cha trống mà ô tự động vẫn có giá trị ⇒ giá trị không do hệ thống điền theo ô cha
                throw mismatch(label, value, parentLabels);
            }
        }
        String cacheKey = f.getGridKey() + "|" + f.getFieldKey() + "|" + params;
        List<DocFieldOptionDto> options = ctx.cache().computeIfAbsent(cacheKey,
                k -> optionService.getOptions(ctx.docTypeCode(), f.getFieldKey(), f.getGridKey(), params));
        int maxRows = DocFieldOptionService.maxRowsFor(f);
        if (options.size() >= maxRows) {
            log.warn("Bỏ kiểm ô tự động {}: danh sách đủ {} dòng, có thể đã bị cắt", f.getFieldKey(), maxRows);
            return;
        }
        if (options.stream().noneMatch(o -> sameValue(o.getValue(), value)
                && (!"TREESELECT".equalsIgnoreCase(f.getWidget()) || !Boolean.FALSE.equals(o.getSelectable())))) {
            throw mismatch(label, value, parentLabels);
        }
    }

    /** Giá trị ô cha: dòng lưới (nếu có khoá) → đầu form → ngữ cảnh menu. */
    private static String parentValue(VerifyContext ctx, Map<String, String> row, String parentKey) {
        String v = row != null && row.containsKey(parentKey) ? row.get(parentKey) : ctx.header().get(parentKey);
        return ValidationUtils.isBlank(v) ? ctx.context().get(parentKey.toUpperCase(Locale.ROOT)) : v;
    }

    private ValidationException mismatch(String label, String value, String parentLabels) {
        log.warn("Ô tự động lệch nguồn: {} = {} (theo {})", label, value, parentLabels);
        return new ValidationException(messageHelper.getMessage(
                "businessMinutes.validation.autoField.mismatch", label, value, parentLabels));
    }

    /** Ô cha đang ẩn theo VISIBLE_WHEN (FE gửi '') ⇒ ô con không kiểm được theo nó. */
    private static boolean parentHidden(List<DocTypeField> fields, DocTypeField child, String parentKey,
                                        Map<String, String> visibleCtx) {
        return fields.stream()
                .filter(p -> parentKey.equalsIgnoreCase(p.getFieldKey())
                        && (p.getGridKey() == null || p.getGridKey().equalsIgnoreCase(child.getGridKey())))
                .anyMatch(p -> !ValidationUtils.isBlank(p.getVisibleWhen())
                        && !VisibleWhenEvaluator.evaluate(p.getVisibleWhen(), visibleCtx));
    }

    /** Số so theo giá trị (500 = 500.000), còn lại so chuỗi đã cắt khoảng trắng. */
    private static boolean sameValue(String option, String value) {
        if (option == null) {
            return false;
        }
        String a = option.trim();
        String b = value.trim();
        if (a.equals(b)) {
            return true;
        }
        try {
            return new BigDecimal(a.replace(",", "")).compareTo(new BigDecimal(b.replace(",", ""))) == 0;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private static List<Map<String, String>> rowsOf(Map<String, List<Map<String, String>>> gridAttrs, String gridKey) {
        if (gridAttrs == null) {
            return List.of();
        }
        for (Map.Entry<String, List<Map<String, String>>> e : gridAttrs.entrySet()) {
            if (e.getKey() != null && e.getKey().equalsIgnoreCase(gridKey) && e.getValue() != null) {
                return e.getValue();
            }
        }
        return List.of();
    }

    /** Khoá phụ thuộc tuỳ chọn viết dạng "KEY?" — bỏ dấu ? cuối. */
    private static String stripOptionalMark(String key) {
        return key.endsWith("?") ? key.substring(0, key.length() - 1) : key;
    }

    private static List<String> parseKeys(String dependsOn) {
        List<String> keys = new ArrayList<>();
        if (dependsOn != null) {
            for (String k : dependsOn.split(",")) {
                if (!k.isBlank()) {
                    keys.add(stripOptionalMark(k.trim()));
                }
            }
        }
        return keys;
    }

    private static boolean isOptional(String dependsOn, String key) {
        return dependsOn != null && java.util.Arrays.stream(dependsOn.split(","))
                .map(String::trim).anyMatch(k -> k.equalsIgnoreCase(key + "?"));
    }

    private static String sourceKind(DocTypeField f, DocFieldKey keyInfo) {
        if (!ValidationUtils.isBlank(f.getSourceKind())) {
            return f.getSourceKind();
        }
        return keyInfo != null ? keyInfo.getSourceKind() : null;
    }

    private static void putIfPresent(Map<String, String> map, String key, String value) {
        if (value != null && !value.isBlank()) {
            map.put(key, value.trim());
        }
    }
}
