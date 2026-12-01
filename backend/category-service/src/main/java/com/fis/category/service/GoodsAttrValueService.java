package com.fis.category.service;

import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.data.service.BaseService;

import java.util.List;

public interface GoodsAttrValueService extends BaseService<GoodsAttributeValue, Long> {
    List<GoodsAttributeValueDto> getValuesByAttributeId(Long attributeId);

    List<GoodsAttributeValueDto> getValuesByGoodsId(Long goodsId);
}
