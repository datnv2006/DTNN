package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Cột hiển thị trên lưới tra cứu của RIÊNG một loại chứng từ — ánh xạ bảng
 * {@code DOC_TYPE_LIST_COL}. Không dùng chung giữa các chứng từ: cần cột khác nhau thì tách
 * mã chứng từ.
 *
 * @author system
 * @since 2026-09-22
 */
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

    /** DOC_FIELD_KEY.FIELD_KEY — nhận cả khoá STORAGE=HEADER lẫn ATTR. */
    @Column(name = "FIELD_KEY", length = 60, nullable = false)
    private String fieldKey;

    /** NULL = dùng DOC_FIELD_KEY.LABEL_VI. */
    @Column(name = "LABEL", length = 255)
    private String label;

    /** Thứ tự cột từ TRÁI sang PHẢI trên lưới danh sách. */
    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    @Column(name = "IS_SORTABLE", nullable = false)
    private Integer isSortable;

    /** 1 = mặc định hiện; người dùng ẩn/hiện thêm ngay trên lưới. */
    @Column(name = "IS_DEFAULT", nullable = false)
    private Integer isDefault;

    @Column(name = "WIDTH_PX")
    private Integer widthPx;

    /** 1 = cột nằm trong ô TÌM NHANH. */
    @Column(name = "IN_QUICK_SEARCH", nullable = false)
    private Integer inQuickSearch;

    /** 1 = cột hiện thành MỘT Ô RIÊNG ở khối lọc nâng cao. */
    @Column(name = "IN_ADV_FILTER", nullable = false)
    private Integer inAdvFilter;

    /** EQ|LIKE|BETWEEN|IN — dùng cho lọc nâng cao. */
    @Column(name = "FILTER_OP", length = 10)
    private String filterOp;

    /** Thứ tự trong KHỐI LỌC, khác thứ tự cột. */
    @Column(name = "FILTER_SORT_ORDER")
    private Integer filterSortOrder;

    /** Nhãn riêng ở ô lọc; NULL = dùng LABEL. */
    @Column(name = "FILTER_LABEL", length = 255)
    private String filterLabel;

    /** NULL = theo DOC_FIELD_KEY.CLICK_ACTION. */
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
