package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Khối (nhóm có tiêu đề) trên form của một loại chứng từ — ánh xạ bảng {@code DOC_TYPE_SECTION}.
 * Lưới cũng là một khối ({@code KIND=GRID}) nên bố cục form là MỘT danh sách khối duy nhất,
 * xếp theo {@code SORT_ORDER}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_SECTION")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeSection {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_SECTION")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_SECTION", name = "SEQ_DOC_TYPE_SECTION", allocationSize = 1)
    @Column(name = "DOC_TYPE_SECTION_ID")
    private Long docTypeSectionId;

    /** Chứng từ chứa khối này. Raw id, KHÔNG @ManyToOne (0 FK — CLAUDE.md §6). */
    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** Mã khối, UNIQUE trong một chứng từ. DOC_TYPE_FIELD.SECTION_CODE trỏ vào đây. */
    @Column(name = "SECTION_CODE", length = 60, nullable = false)
    private String sectionCode;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Thứ tự khối trên form — kể cả khối lưới. */
    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    /** FIELDS | GRID. */
    @Column(name = "KIND", length = 20, nullable = false)
    private String kind;

    /** Lưới nào, khi KIND=GRID — DOC_TYPE_GRID.GRID_KEY. */
    @Column(name = "GRID_KEY", length = 60)
    private String gridKey;

    /** Khối chia mấy cột (1/2/3). */
    @Column(name = "COL_COUNT")
    private Integer colCount;

    @Column(name = "COLLAPSIBLE", nullable = false)
    private Integer collapsible;

    @Column(name = "DEFAULT_OPEN", nullable = false)
    private Integer defaultOpen;

    /** Biểu thức điều kiện hiện khối; rỗng = luôn hiện. */
    @Column(name = "VISIBLE_WHEN", length = 500)
    private String visibleWhen;

    /** 1=Hiệu lực, 0=Hết hiệu lực. */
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
