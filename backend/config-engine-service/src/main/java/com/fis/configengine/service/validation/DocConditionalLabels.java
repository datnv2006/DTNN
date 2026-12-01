package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocFieldRuleConfigDto;
import com.fis.configengine.dto.DocTypeConfigDto;
import org.springframework.beans.BeanUtils;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Nhãn ô theo điều kiện — luật {@code DOC_FIELD_RULE.RULE_KIND = 'LABEL'}: {@code APPLY_WHEN} là điều kiện (cùng cú pháp
 * VISIBLE_WHEN, vd {@code METHOD IN ('NHAP_DCNB')}), {@code RULE_PARAM} là nhãn thay cho {@code DOC_TYPE_FIELD.LABEL}.
 * Dùng khi cùng một ô mang tên khác nhau theo hình thức (0-thiet-ke-tong-quan.md §4.4.1: Số QĐ giao NV nhập hàng /
 * Số QĐ điều chuyển / giao NV nhập hàng / Số QĐ kiểm kê) mà UNIQUE (DOC_TYPE_ID, GRID_KEY, FIELD_KEY) không cho khai 2 ô.
 *
 * <p>Nhiều luật cùng ô: luật đầu tiên khớp theo {@code SORT_ORDER} (rỗng xếp cuối) — cấu hình nên để điều kiện loại trừ
 * nhau. Không luật nào khớp ⇒ giữ nhãn gốc. Biểu thức hỏng ⇒ không khớp. Không phải luật kiểm tra dữ liệu.</p>
 */
public final class DocConditionalLabels {

    public static final String RULE_KIND = "LABEL";

    private DocConditionalLabels() {
    }

    public static boolean isLabelRule(DocFieldRuleConfigDto rule) {
        return rule != null && rule.getRuleKind() != null && RULE_KIND.equalsIgnoreCase(rule.getRuleKind().trim());
    }

    /** Khoá tra nhãn: ô đầu form = FIELD_KEY; cột lưới = {@code GRID_KEY.FIELD_KEY} (viết hoa). */
    public static String keyOf(String gridKey, String fieldKey) {
        String field = fieldKey == null ? "" : fieldKey.trim().toUpperCase(Locale.ROOT);
        return gridKey == null || gridKey.isBlank() ? field : gridKey.trim().toUpperCase(Locale.ROOT) + "." + field;
    }

    /** Nhãn đang áp theo ngữ cảnh {@code ctx}, khoá theo {@link #keyOf}; ô không có luật khớp thì không có mặt. */
    public static Map<String, String> resolve(List<DocFieldRuleConfigDto> rules, Map<String, String> ctx) {
        Map<String, String> labels = new LinkedHashMap<>();
        if (rules == null || rules.isEmpty()) {
            return labels;
        }
        rules.stream()
                .filter(DocConditionalLabels::isLabelRule)
                .filter(r -> r.getFieldKey() != null && r.getRuleParam() != null && !r.getRuleParam().isBlank())
                .sorted(Comparator.comparing(DocFieldRuleConfigDto::getSortOrder,
                        Comparator.nullsLast(Comparator.naturalOrder())))
                .forEach(r -> {
                    String key = keyOf(r.getGridKey(), r.getFieldKey());
                    if (!labels.containsKey(key) && DocFieldExpressionEvaluator.matchesStrict(r.getApplyWhen(), ctx)) {
                        labels.put(key, r.getRuleParam().trim());
                    }
                });
        return labels;
    }

    /**
     * Bản sao nông của {@code config} mang nhãn ô đầu form đã đổi theo ngữ cảnh — để câu báo lỗi kiểm tra dùng đúng tên ô
     * người dùng đang thấy. Không có luật khớp thì trả lại chính {@code config}.
     */
    public static DocTypeConfigDto withLabels(DocTypeConfigDto config, Supplier<Map<String, String>> ctx) {
        if (config == null || config.getRules() == null
                || config.getRules().stream().noneMatch(DocConditionalLabels::isLabelRule)) {
            return config;
        }
        Map<String, String> labels = resolve(config.getRules(), ctx.get());
        if (labels.isEmpty()) {
            return config;
        }
        Map<String, String> merged = new HashMap<>(config.getLabelByFieldKey() == null ? Map.of() : config.getLabelByFieldKey());
        labels.forEach((key, label) -> {
            if (!key.contains(".")) {
                merged.keySet().stream().filter(k -> k.equalsIgnoreCase(key)).findFirst()
                        .ifPresentOrElse(k -> merged.put(k, label), () -> merged.put(key, label));
            }
        });
        DocTypeConfigDto view = new DocTypeConfigDto();
        BeanUtils.copyProperties(config, view);
        view.setLabelByFieldKey(merged);
        return view;
    }
}
