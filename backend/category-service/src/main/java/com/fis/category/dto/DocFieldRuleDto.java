package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một luật kiểm tra (tab "Luật kiểm tra"). {@code fieldKey} là mã khoá trường bị áp luật —
 * chứng từ đọc/ghi tự resolve sang {@code DOC_FIELD_RULE.DOC_TYPE_FIELD_ID} thật ở tầng service
 * (xem {@code DocFieldRuleSync}), FE không cần biết ID vật lý của trường.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocFieldRuleDto {

    private Long docFieldRuleId;

    /** Khoá trường bị áp luật (đầu form hoặc cột lưới của chính chứng từ này). */
    private String fieldKey;

    /** Lưới chứa cột áp luật; null = trường đầu form. Không phải cột DB mới. */
    private String gridKey;

    /** REQUIRED|MIN|MAX|MIN_LEN|MAX_LEN|REGEX|COMPARE|UNIQUE|UNIQUE_SCOPED|EXPR|ACCESS_SCOPE|SOURCE_MEMBER|ACTION_POLICY. */
    private String ruleKind;

    private String ruleParam;
    private String compareField;
    private String compareOp;
    private String applyWhen;
    private String msgKey;
    private String severity;
    private Integer sortOrder;
    private Integer status;
}
