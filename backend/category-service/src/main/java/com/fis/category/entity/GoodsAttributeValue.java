package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;

/**
 * Giá trị chọn của thuộc tính kiểu danh sách — ánh xạ bảng GOODS_ATTRIBUTE_VALUE.
 * Chỉ dùng khi {@link GoodsAttribute#getDataType()} thuộc DROPDOWN/MULTISELECT/CHECKLIST.
 *
 * @author system
 * @since 2026-09-03
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_ATTRIBUTE_VALUE")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsAttributeValue {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_ATTRIBUTE_VALUE")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_ATTRIBUTE_VALUE", name = "SEQ_GOODS_ATTRIBUTE_VALUE", allocationSize = 1)
    @Column(name = "VALUE_ID")
    private Long id;

    @Column(name = "ATTRIBUTE_ID")
    private Long attributeId;

    @Column(name = "VALUE_CODE")
    private String valueCode;

    @Column(name = "VALUE_LABEL")
    private String valueLabel;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY")
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY")
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
