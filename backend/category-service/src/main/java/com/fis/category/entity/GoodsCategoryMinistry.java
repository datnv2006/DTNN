package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Bộ/ngành quản lý của loại hàng hóa (bảng GOODS_CATEGORY_MINISTRY).
 * Quan hệ 1-N với GOODS_CATEGORY phục vụ multiselect Bộ/ngành.
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_CATEGORY_MINISTRY")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsCategoryMinistry {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_CATEGORY_MINISTRY")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_CATEGORY_MINISTRY", name = "SEQ_GOODS_CATEGORY_MINISTRY", allocationSize = 1)
    @Column(name = "CATEGORY_MINISTRY_ID")
    private Long id;

    @Column(name = "GOODS_CATEGORY_ID", nullable = false)
    private Long goodsCategoryId;

    @Column(name = "MINISTRY_CODE", length = 20, nullable = false)
    private String ministryCode;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
