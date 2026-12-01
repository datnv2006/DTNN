package com.fis.configengine.dto;

import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Luật kiểm tra dữ liệu đang bật ({@code DOC_FIELD_RULE}, {@code STATUS<>0}) của một loại chứng từ.
 */
@Data
@NoArgsConstructor
public class DocFieldRuleConfigDto {

    /** Khoá trường bị áp luật (đầu form hoặc cột lưới của chính chứng từ này). */
    private String fieldKey;

    /** Lưới chứa cột bị áp luật (DOC_TYPE_FIELD.GRID_KEY); null = trường đầu form hoặc không rõ. */
    private String gridKey;

    /** REQUIRED|MIN|MAX|MIN_LEN|MAX_LEN|REGEX|COMPARE|UNIQUE|UNIQUE_SCOPED|EXPR. */
    private String ruleKind;

    private String ruleParam;
    private String compareField;
    private String compareOp;
    private String applyWhen;
    private String msgKey;

    /** ERROR = chặn lưu; WARN = chỉ cảnh báo. */
    private String severity;

    /** DOC_FIELD_RULE.SORT_ORDER — thứ tự xét luật nhãn theo điều kiện ({@code LABEL}); null xếp cuối. */
    private Integer sortOrder;
}
