package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsAttributeAssignResponse {

    private Long id;
    private Long goodsId;
    private Long attributeId;
    private String attributeName;
    private String attributeCode;
    private Long valueId;
    private String valueLabel;
    private String attrValue;
    private Integer status;
}
