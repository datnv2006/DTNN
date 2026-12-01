package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Một cột trong bộ cột danh sách (bảng {@code WF_COLUMN_SET_ITEM}).
 *
 * <p>Không khai quan hệ JPA sang {@link WfColumnSet} — theo luật DB chốt 2026-08-13, DB không có
 * FOREIGN KEY, chỉ có index trên {@code COLUMN_SET_ID}. Service tự nạp con theo id cha.
 *
 * @author system
 * @since 2026-08-21
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "WF_COLUMN_SET_ITEM")
@AllArgsConstructor
@NoArgsConstructor
public class WfColumnSetItem {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_WF_COLUMN_SET_ITEM")
    @SequenceGenerator(sequenceName = "SEQ_WF_COLUMN_SET_ITEM", name = "SEQ_WF_COLUMN_SET_ITEM", allocationSize = 1)
    @Column(name = "ITEM_ID")
    private Long id;

    @Column(name = "COLUMN_SET_ID", nullable = false)
    private Long columnSetId;

    /** Thứ tự cột từ trái sang, đánh từ 1. */
    @Column(name = "SORT_ORDER", nullable = false)
    private Integer sortOrder;

    /**
     * Tên trường trong DTO ({@code docNo}, {@code planYear}…).
     * Tiền tố {@code _} = cột giá trị cố định, không đọc DTO (vd {@code _uom}).
     */
    @Column(name = "FIELD_KEY", length = 100, nullable = false)
    private String fieldKey;

    /** Key i18n của NHÃN cột, vd {@code workflow.column.planYear}. */
    @Column(name = "LABEL_KEY", length = 200, nullable = false)
    private String labelKey;

    /** Key i18n của GIÁ TRỊ cố định — chỉ dùng với cột tiền tố {@code _}. */
    @Column(name = "STATIC_LABEL_KEY", length = 200)
    private String staticLabelKey;

    /** Render badge màu theo trạng thái 1/0. */
    @Column(name = "IS_BADGE")
    private Integer isBadge;

    /** Render {@code dd/MM/yyyy} 1/0. */
    @Column(name = "IS_DATE")
    private Integer isDate;

    /** Bấm ô thì chuyển sang tab con này ({@code subTabId} của bước đích); rỗng = cột thường. */
    @Column(name = "LINK_TAB_ID", length = 50)
    private String linkTabId;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
