package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Luật kiểm tra của một trường — ánh xạ bảng {@code DOC_FIELD_RULE}. Một trường có thể mang
 * nhiều luật. Đây là lớp kiểm tra DUY NHẤT vì giá trị lưu ở một cột {@code VARCHAR2}, DB không
 * còn {@code NOT NULL}/{@code CHECK} theo kiểu dữ liệu.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_FIELD_RULE")
@AllArgsConstructor
@NoArgsConstructor
public class DocFieldRule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_FIELD_RULE")
    @SequenceGenerator(sequenceName = "SEQ_DOC_FIELD_RULE", name = "SEQ_DOC_FIELD_RULE", allocationSize = 1)
    @Column(name = "DOC_FIELD_RULE_ID")
    private Long docFieldRuleId;

    /** Trường bị áp luật — DOC_TYPE_FIELD.DOC_TYPE_FIELD_ID. */
    @Column(name = "DOC_TYPE_FIELD_ID", nullable = false)
    private Long docTypeFieldId;

    /** REQUIRED|MIN|MAX|MIN_LEN|MAX_LEN|REGEX|COMPARE|UNIQUE|UNIQUE_SCOPED|EXPR. */
    @Column(name = "RULE_KIND", length = 20, nullable = false)
    private String ruleKind;

    /** Ngưỡng · regex · biểu thức, tuỳ RULE_KIND. */
    @Column(name = "RULE_PARAM", length = 2000)
    private String ruleParam;

    /** FIELD_KEY đối chiếu khi RULE_KIND=COMPARE. */
    @Column(name = "COMPARE_FIELD", length = 60)
    private String compareField;

    /** GT|GTE|LT|LTE|EQ|NE. */
    @Column(name = "COMPARE_OP", length = 10)
    private String compareOp;

    /** Chỉ áp khi điều kiện đúng; rỗng = luôn áp. */
    @Column(name = "APPLY_WHEN", length = 500)
    private String applyWhen;

    /** Khoá i18n thông báo lỗi. */
    @Column(name = "MSG_KEY", length = 200, nullable = false)
    private String msgKey;

    /** ERROR = chặn lưu · WARN = cảnh báo. */
    @Column(name = "SEVERITY", length = 10, nullable = false)
    private String severity;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
