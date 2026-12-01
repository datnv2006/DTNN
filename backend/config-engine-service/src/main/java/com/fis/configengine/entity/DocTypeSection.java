package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản đọc CHỈ ĐỌC của {@code DOC_TYPE_SECTION} (category-service sở hữu CRUD) — khối/nhóm trường trên form.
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

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    @Column(name = "SECTION_CODE", length = 60, nullable = false)
    private String sectionCode;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    @Column(name = "KIND", length = 20, nullable = false)
    private String kind;

    @Column(name = "GRID_KEY", length = 60)
    private String gridKey;

    @Column(name = "COL_COUNT")
    private Integer colCount;

    @Column(name = "COLLAPSIBLE")
    private Integer collapsible;

    @Column(name = "DEFAULT_OPEN")
    private Integer defaultOpen;

    @Column(name = "VISIBLE_WHEN", length = 500)
    private String visibleWhen;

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
