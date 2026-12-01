package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Trường của phiếu · cột của lưới — ánh xạ bảng {@code DOC_TYPE_FIELD}.
 * {@code GRID_KEY = NULL} là trường vùng đầu form (giá trị vào {@code DOC_ATTR}); khác NULL là
 * một CỘT của lưới đó (giá trị vào {@code DOC_GRID_ATTR}).
 *
 * @author system
 * @since 2026-09-22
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

    /** Khối chứa trường — DOC_TYPE_SECTION.SECTION_CODE. */
    @Column(name = "SECTION_CODE", length = 60)
    private String sectionCode;

    /** Thứ tự TRONG KHỐI của nó (hoặc trong lưới), không phải thứ tự toàn form. */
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

    /** Ghi đè DOC_FIELD_KEY.SOURCE_KIND khi chứng từ này lọc khác. */
    @Column(name = "SOURCE_KIND", length = 20)
    private String sourceKind;

    @Column(name = "SOURCE_REF", length = 200)
    private String sourceRef;

    /** FIELD_KEY cha, phân cách phẩy — cha đổi thì NẠP LẠI danh sách của trường này. */
    @Column(name = "DEPENDS_ON", length = 200)
    private String dependsOn;

    @Column(name = "CLEAR_ON_PARENT_CHANGE", nullable = false)
    private Integer clearOnParentChange;

    /** 1 = xoá trắng giá trị khi Nhân bản chứng từ. Bảng là xoá-ghi lại khi lưu cấu hình ⇒ builder mặc định 0. */
    @Builder.Default
    @Column(name = "CLEAR_ON_CLONE", nullable = false)
    private Integer clearOnClone = 0;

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
     * không là liên kết. Chỉ khai cho ô vùng đầu (GRID_KEY NULL).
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
