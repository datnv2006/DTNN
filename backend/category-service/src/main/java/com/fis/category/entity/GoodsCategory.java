package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Danh mục loại hàng hóa (bảng GOODS_CATEGORY).
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_CATEGORY")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_CATEGORY")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_CATEGORY", name = "SEQ_GOODS_CATEGORY", allocationSize = 1)
    @Column(name = "GOODS_CATEGORY_ID")
    private Long id;

    /** Mã loại hàng hóa (duy nhất) */
    @Column(name = "CATEGORY_CODE", length = 50, nullable = false, unique = true)
    private String categoryCode;

    /**
     * Tên loại hàng hóa. Cột DB là CATEGORY_NAME.
     */
    @Column(name = "CATEGORY_NAME", length = 300, nullable = false)
    private String categoryName;

    public String getGoodsClassName() {
        return categoryName;
    }

    public void setGoodsClassName(String goodsClassName) {
        this.categoryName = goodsClassName;
    }

    public static class GoodsCategoryBuilder {
        public GoodsCategoryBuilder goodsClassName(String goodsClassName) {
            this.categoryName = goodsClassName;
            return this;
        }
    }

    /** Ghi chú / Mô tả */
    @Column(name = "DESCRIPTION", length = 3000)
    private String description;

    /** Trạng thái: 1 = Hiệu lực, 0 = Hết hiệu lực */
    @Column(name = "STATUS")
    private Integer status;

    /** Mục đích - AP_DOMAIN TYPE=PURPOSE (BAO_QUAN/DU_TRU/KHAC). Thêm 12/10 */
    @Column(name = "PURPOSE", length = 30)
    private String purpose;

    /** Mục đích (Khác) - bắt buộc khi PURPOSE='2' (Khác; mã cũ 'KHAC'). Thêm 12/10 */
    @Column(name = "PURPOSE_OTHER", length = 300)
    private String purposeOther;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}