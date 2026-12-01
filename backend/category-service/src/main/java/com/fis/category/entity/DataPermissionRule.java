package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Rule phân quyền dữ liệu row-level — ánh xạ bảng DATA_PERMISSION_RULE.
 * Cây điều kiện WHERE lưu ở {@code RULE_JSON} (do query builder sinh), biên dịch bởi
 * {@code com.fis.datapermission.compile.RuleSqlCompiler}.
 *
 * <p>ENTITY_NAME là <b>TÊN BẢNG</b> nghiệp vụ (vd PLAN, STOCK_ORDER) — phải khớp tên bảng trong SQL
 * vì enforcement so tên bảng ở FROM/JOIN. Rule có STATUS=1 thì MỌI câu SELECT chạm bảng đó bị lọc.
 *
 * @author system
 * @since 2026-08-04
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DATA_PERMISSION_RULE")
@AllArgsConstructor
@NoArgsConstructor
public class DataPermissionRule {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DATA_PERMISSION_RULE")
    @SequenceGenerator(sequenceName = "SEQ_DATA_PERMISSION_RULE", name = "SEQ_DATA_PERMISSION_RULE",
            allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** Tên BẢNG nghiệp vụ áp dụng (UPPERCASE), vd PLAN / STOCK_ORDER / WAREHOUSE. */
    @Column(name = "ENTITY_NAME", length = 100, nullable = false)
    private String entityName;

    /** Mã rule — unique trong 1 entity. */
    @Column(name = "RULE_CODE", length = 100, nullable = false)
    private String ruleCode;

    @Column(name = "RULE_NAME", length = 200, nullable = false)
    private String ruleName;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    /** Cây điều kiện WHERE dạng JSON: {combinator, rules[{field, operator, value}]}. */
    @Lob
    @Column(name = "RULE_JSON")
    private String ruleJson;

    /** 1 = được enforce, 0 = tắt (rollback bằng dữ liệu, không cần deploy). */
    @Column(name = "STATUS", nullable = false)
    private Integer status;

    @Column(name = "CREATED_BY", length = 36)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 36)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
