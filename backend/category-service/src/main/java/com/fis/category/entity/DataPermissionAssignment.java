package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Gán rule phân quyền dữ liệu cho GLOBAL / USER — ánh xạ bảng DATA_PERMISSION_ASSIGNMENT.
 * v1 chỉ xử lý SUBJECT_TYPE = GLOBAL và USER; GROUP giữ trong CHECK constraint để mở rộng sau.
 *
 * <p>RULE_ID là raw id tham chiếu DATA_PERMISSION_RULE. Thêm @ManyToOne(insertable=false, updatable=false) để support JOIN trong search keyword.
 *
 * @author system
 * @since 2026-08-04
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DATA_PERMISSION_ASSIGNMENT")
@AllArgsConstructor
@NoArgsConstructor
public class DataPermissionAssignment {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DATA_PERMISSION_ASSIGNMENT")
    @SequenceGenerator(sequenceName = "SEQ_DATA_PERMISSION_ASSIGNMENT",
            name = "SEQ_DATA_PERMISSION_ASSIGNMENT", allocationSize = 1)
    @Column(name = "ID")
    private Long id;

    /** GLOBAL | GROUP | USER. */
    @Column(name = "SUBJECT_TYPE", length = 10, nullable = false)
    private String subjectType;

    /** null = GLOBAL; UUID Keycloak (sub) = USER; id nhóm = GROUP. */
    @Column(name = "SUBJECT_ID", length = 64)
    private String subjectId;

    /** Phải khớp {@code DataPermissionRule.entityName} của rule được gán. */
    @Column(name = "ENTITY_NAME", length = 100, nullable = false)
    private String entityName;

    @Column(name = "RULE_ID", nullable = false)
    private Long ruleId;

    /** Relationship đến DataPermissionRule để support search theo rule name */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "RULE_ID", insertable = false, updatable = false)
    private DataPermissionRule dataPermissionRule;

    /** Thứ tự ưu tiên khi 1 subject có nhiều rule (nhỏ = trước). */
    @Column(name = "PRIORITY", nullable = false)
    private Integer priority;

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
