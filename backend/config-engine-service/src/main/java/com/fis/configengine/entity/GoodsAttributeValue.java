package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Giá trị chọn của thuộc tính kiểu danh sách (bảng GOODS_ATTRIBUTE_VALUE).
 * Chỉ dùng khi {@link GoodsAttribute#getDataType()} thuộc DROPDOWN/MULTISELECT/CHECKLIST.
 *
 * @author system
 * @since 2026-08-03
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

    @Column(name = "ATTRIBUTE_ID", nullable = false)
    private Long attributeId;

    @Column(name = "VALUE_CODE", length = 300, nullable = false)
    private String valueCode;

    @Column(name = "VALUE_LABEL", length = 300, nullable = false)
    private String valueLabel;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;

    @Column(name = "STATUS")
    private Integer status;
}
