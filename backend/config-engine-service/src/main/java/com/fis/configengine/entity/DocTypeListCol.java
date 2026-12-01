package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/** Cột màn danh sách + cấu hình tìm kiếm của một loại chứng từ (DOC_TYPE_LIST_COL, CRUD ở category-service; ở đây chỉ đọc). */
@Getter
@Setter
@Entity
@Builder
@Table(name = "DOC_TYPE_LIST_COL")
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeListCol {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_TYPE_LIST_COL")
    @SequenceGenerator(sequenceName = "SEQ_DOC_TYPE_LIST_COL", name = "SEQ_DOC_TYPE_LIST_COL", allocationSize = 1)
    @Column(name = "DOC_TYPE_LIST_COL_ID")
    private Long docTypeListColId;

    @Column(name = "DOC_TYPE_ID", nullable = false)
    private Long docTypeId;

    /** Khoá trường — DOC_FIELD_KEY.FIELD_KEY, cả STORAGE=HEADER lẫn ATTR. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    @Column(name = "LABEL", length = 255)
    private String label;

    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    @Column(name = "IS_SORTABLE", nullable = false)
    private Integer isSortable;

    @Column(name = "IS_DEFAULT", nullable = false)
    private Integer isDefault;

    @Column(name = "WIDTH_PX")
    private Integer widthPx;

    /** 1 = nằm trong ô tìm nhanh (OR LIKE trên các cột bật cờ). */
    @Column(name = "IN_QUICK_SEARCH", nullable = false)
    private Integer inQuickSearch;

    /** 1 = có ô riêng ở khối lọc nâng cao (AND giữa các ô). */
    @Column(name = "IN_ADV_FILTER", nullable = false)
    private Integer inAdvFilter;

    /** Toán tử lọc nâng cao: EQ | LIKE | BETWEEN | IN. */
    @Column(name = "FILTER_OP", length = 10)
    private String filterOp;

    @Column(name = "FILTER_SORT_ORDER")
    private Integer filterSortOrder;

    @Column(name = "FILTER_LABEL", length = 255)
    private String filterLabel;

    @Column(name = "CLICK_ACTION", length = 30)
    private String clickAction;

    @Column(name = "CLICK_TARGET", length = 200)
    private String clickTarget;

    /** Điều kiện của cả dòng (cột, tìm nhanh, lọc, xuất Excel) trên ngữ cảnh DIRECTION/METHOD/PROCESS_KEY; rỗng = luôn có. */
    @Column(name = "VISIBLE_WHEN", length = 500)
    private String visibleWhen;

    /** Điều kiện riêng của ô lọc nâng cao, xét sau VISIBLE_WHEN; rỗng = theo IN_ADV_FILTER. */
    @Column(name = "FILTER_WHEN", length = 500)
    private String filterWhen;

    /** 1 = Hiệu lực, 0 = Hết hiệu lực. */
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
