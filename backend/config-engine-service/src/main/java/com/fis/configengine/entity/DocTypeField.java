package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bản đọc CHỈ ĐỌC của {@code DOC_TYPE_FIELD} (category-service sở hữu CRUD) — trường của phiếu ·
 * cột của lưới. {@code GRID_KEY = NULL} là trường vùng đầu form; khác NULL là cột của lưới đó.
 * Xem javadoc {@link DocType} về lý do có bản đọc riêng (không gọi HTTP).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_FIELD")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeField {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_FIELD")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_FIELD", name = "SEQ_DOC_TYPE_FIELD", allocationSize = 1)
    @Column(name = "DOC_TYPE_FIELD_ID")
    private Long docTypeFieldId;

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** → DOC_FIELD_KEY.FIELD_KEY. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** NULL = vùng đầu form; ≠NULL = cột của lưới này (DOC_TYPE_GRID.GRID_KEY). */
    @Column(name = "GRID_KEY", length = 60)
    private String gridKey;

    @Column(name = "SECTION_CODE", length = 60)
    private String sectionCode;

    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    @Column(name = "COL_SPAN")
    private Integer colSpan;

    /** NULL = lấy DOC_FIELD_KEY.LABEL_VI. */
    @Column(name = "LABEL", length = 255)
    private String label;

    @Column(name = "PLACEHOLDER", length = 255)
    private String placeholder;

    /** INPUT|NUMBER|DATE|SELECT|MULTISELECT|CHECKBOX|RADIO|TEXTAREA|FILE|LABEL. */
    @Column(name = "WIDGET", length = 20, nullable = false)
    private String widget;

    @Column(name = "SOURCE_KIND", length = 20)
    private String sourceKind;

    @Column(name = "SOURCE_REF", length = 200)
    private String sourceRef;

    @Column(name = "DEPENDS_ON", length = 200)
    private String dependsOn;

    @Column(name = "CLEAR_ON_PARENT_CHANGE", nullable = false)
    private Integer clearOnParentChange;

    /** 1 = xoá trắng giá trị khi Nhân bản (số tự sinh không cần cờ này — bản sao luôn cấp số mới). */
    @Column(name = "CLEAR_ON_CLONE")
    private Integer clearOnClone;

    @Column(name = "VISIBLE_WHEN", length = 500)
    private String visibleWhen;

    @Column(name = "READONLY_WHEN", length = 500)
    private String readonlyWhen;

    /** Cột lưới của lưới có dòng đầu: FIELD_KEY ô đầu form cấp giá trị cho cột này ở dòng đầu; NULL = ô trống. */
    @Column(name = "LEAD_ROW_FROM", length = 60)
    private String leadRowFrom;

    @Column(name = "DEFAULT_EXPR", length = 500)
    private String defaultExpr;

    /**
     * Vai liên kết của ô trên loại chứng từ này, ghi đè {@code DOC_FIELD_KEY.LINK_TYPE}: NULL = theo khoá, {@code NONE} = ô
     * không là liên kết. Chỉ có nghĩa với ô vùng đầu (GRID_KEY NULL).
     */
    @Column(name = "LINK_TYPE", length = 50)
    private String linkType;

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
