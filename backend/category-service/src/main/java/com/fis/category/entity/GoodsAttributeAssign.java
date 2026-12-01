package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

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
    private Long assignId;

    @Column(name = "GOODS_ID", nullable = false)
    private Long goodsId;

    @Column(name = "ATTRIBUTE_ID", nullable = false)
    private Long attributeId;

    @Column(name = "VALUE_ID")
    private Long valueId;

    @Column(name = "ATTR_VALUE", length = 500)
    private String attrValue;

    @Column(name = "SORT_ORDER")
    private Long sortOrder;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;

    @Column(name = "STATUS")
    private Integer status;
}
