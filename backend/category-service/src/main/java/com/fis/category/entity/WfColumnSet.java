package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bộ cột danh sách của 1 bước quy trình (bảng {@code WF_COLUMN_SET}).
 *
 * <p>BPMN chỉ giữ MÃ bộ cột — {@code <flowable:property name="columnSet" value="plan-import"/>};
 * tập cột thật nằm ở đây và ở {@link WfColumnSetItem}. Thay cho {@code BY_STEP} viết cứng ở FE
 * ({@code components/workflow/list-columns.ts}).
 *
 * <p>Vì sao không nhồi cả bảng cột vào BPMN: có bước tới 11 cột, mỗi cột 5 thuộc tính — thành chuỗi
 * không ai sửa nổi trên màn Thiết kế quy trình và mất kiểm tra kiểu.
 *
 * @author system
 * @since 2026-08-21
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "WF_COLUMN_SET")
@AllArgsConstructor
@NoArgsConstructor
public class WfColumnSet {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_WF_COLUMN_SET")
    @SequenceGenerator(sequenceName = "SEQ_WF_COLUMN_SET", name = "SEQ_WF_COLUMN_SET", allocationSize = 1)
    @Column(name = "COLUMN_SET_ID")
    private Long id;

    /** = giá trị {@code flowable:property columnSet} trong BPMN. Khoá nghiệp vụ, UNIQUE. */
    @Column(name = "SET_CODE", length = 100, nullable = false)
    private String setCode;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    @Column(name = "DESCRIPTION", length = 1000)
    private String description;

    /** Hiệu lực 1/0. */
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
