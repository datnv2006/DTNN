package com.fis.configengine.entity;

import jakarta.persistence.*;
import lombok.*;

/**
 * Thuộc tính + giá trị gán cho 1 hàng hóa (bảng GOODS_ATTRIBUTE_ASSIGN) —
 * bảng "Thuộc tính hàng hóa" ở màn Danh mục hàng DTQG.
 * Thay cho GOODS_PRESERVATION (bỏ 2026-08-03, xem migrate-goods-preservation.sql).
 * Dùng VALUE_ID (thuộc tính kiểu danh sách) HOẶC ATTR_VALUE (nhập tay).
 *
 * @author system
 * @since 2026-08-03
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "GOODS_ATTRIBUTE_ASSIGN")
@AllArgsConstructor
@NoArgsConstructor
public class GoodsAttributeAssign {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_GOODS_ATTRIBUTE_ASSIGN")
    @SequenceGenerator(sequenceName = "SEQ_GOODS_ATTRIBUTE_ASSIGN", name = "SEQ_GOODS_ATTRIBUTE_ASSIGN", allocationSize = 1)
    @Column(name = "ASSIGN_ID")
    private Long id;

    @Column(name = "GOODS_ID", nullable = false)
    private Long goodsId;

    @Column(name = "ATTRIBUTE_ID", nullable = false)
    private Long attributeId;

    @Column(name = "VALUE_ID")
    private Long valueId;

    @Column(name = "ATTR_VALUE", length = 500)
    private String attrValue;

    @Column(name = "SORT_ORDER")
    private Integer sortOrder;
}
