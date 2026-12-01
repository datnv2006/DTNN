package com.fis.category.model.request;

import lombok.*;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsAttrAssignPayload {
    private Long id;
    private Long goodsId;
    private Long attributeId;
    private Long valueId;
    private String attrValue;
    private Long sortOrder;
    private Integer status;
}
