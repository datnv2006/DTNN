package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Lưới (bảng nhập nhiều dòng) bên trong form chứng từ — ánh xạ bảng {@code DOC_TYPE_GRID}.
 *
 * @author system
 * @since 2026-09-22
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_GRID")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeGrid {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_GRID")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_GRID", name = "SEQ_DOC_TYPE_GRID", allocationSize = 1)
    @Column(name = "DOC_TYPE_GRID_ID")
    private Long docTypeGridId;

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** Mã lưới: GOODS/SERIAL/WEIGH..., UNIQUE trong một chứng từ. */
    @Column(name = "GRID_KEY", length = 60, nullable = false)
    private String gridKey;

    @Column(name = "NAME", length = 255, nullable = false)
    private String name;

    /** Khối chứa lưới ({@code DOC_TYPE_SECTION.SECTION_CODE}); một khối trộn trường + nhiều lưới. NULL = cuối form. */
    @Column(name = "SECTION_CODE", length = 60)
    private String sectionCode;

    /** Vị trí trong khối = số trường của khối đứng trước lưới (0 = đầu khối); NULL = cuối khối. */
    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    /** FIELD_KEY một cột của lưới: mỗi giá trị vẽ thành 1 bảng con (vd CRITERIA theo CRITERIA_GROUP). */
    @Column(name = "GROUP_BY_FIELD", length = 60)
    private String groupByField;

    /** Điều kiện hiện riêng của lưới; lưới hiện khi điều kiện của KHỐI và của cột này cùng đúng. Rỗng = luôn hiện. */
    @Column(name = "VISIBLE_WHEN", length = 500)
    private String visibleWhen;

    /** Khác NULL = lưới có dòng đầu (vd dòng I của BBDC) vẽ trước các dòng dữ liệu; giá trị = chữ ở ô STT. Chỉ hiển thị. */
    @Column(name = "LEAD_ROW_LABEL", length = 60)
    private String leadRowLabel;

    /** Khác NULL (cùng GROUP_BY_FIELD) = mỗi bảng con là thẻ gập/mở, huy hiệu "<nhãn>: đã nhập/tổng". */
    @Column(name = "GROUP_BADGE_LABEL", length = 100)
    private String groupBadgeLabel;

    @Column(name = "ALLOW_ADD_ROW", nullable = false)
    private Integer allowAddRow;

    @Column(name = "ALLOW_DEL_ROW", nullable = false)
    private Integer allowDelRow;

    @Column(name = "MIN_ROWS")
    private Integer minRows;

    /** NULL = không giới hạn. */
    @Column(name = "MAX_ROWS")
    private Integer maxRows;

    @Column(name = "ALLOW_IMPORT_XLS", nullable = false)
    private Integer allowImportXls;

    /** MANUAL|PARENT|API|STOCK|SQL. */
    @Column(name = "SOURCE_KIND", length = 20, nullable = false)
    private String sourceKind;

    /** ITG_ENDPOINT.CODE khi SOURCE_KIND=API; REPORT_API.CODE khi SOURCE_KIND=SQL. */
    @Column(name = "SOURCE_REF", length = 200)
    private String sourceRef;

    /** 1 = VẼ dòng tổng ở cuối lưới — chỉ là cờ hiển thị. */
    @Column(name = "HAS_TOTAL_ROW", nullable = false)
    private Integer hasTotalRow;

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
