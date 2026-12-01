package com.fis.category.service.impl;

import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.entity.Goods;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.category.model.mapper.GoodsAttributeValueMapper;
import com.fis.category.repository.GoodsAttributeRepository;
import com.fis.category.repository.GoodsAttributeValueRepository;
import com.fis.category.repository.GoodsRepository;
import com.fis.category.service.GoodsAttrValueService;
import com.fis.data.service.impl.BaseServiceImpl;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class GoodsAttrValueServiceImpl
        extends BaseServiceImpl<GoodsAttributeValue, Long, GoodsAttributeValueRepository>
        implements GoodsAttrValueService {

    private static final String LEGACY_STORAGE_DURATION_ATTRIBUTE_CODE = "TT-THLK";

    private final GoodsAttributeValueMapper goodsAttributeValueMapper;
    private final GoodsAttributeRepository goodsAttributeRepository;
    private final GoodsRepository goodsRepository;

    @Override
    public List<GoodsAttributeValueDto> getValuesByAttributeId(Long attributeId) {
        if (attributeId == null) {
            return new ArrayList<>();
        }
        List<GoodsAttributeValue> values = repo.findByAttributeIdOrderBySortOrderAsc(attributeId);
        return values.stream().map(goodsAttributeValueMapper::toDto).toList();
    }

    @Override
    public List<GoodsAttributeValueDto> getValuesByGoodsId(Long goodsId) {
        if (goodsId == null) {
            return new ArrayList<>();
        }
        Goods goods = goodsRepository.findById(goodsId).orElse(null);
        if (goods == null || goods.getGoodsCategoryId() == null) {
            return new ArrayList<>();
        }
        List<GoodsAttribute> attributes = goodsAttributeRepository.findApplicableAttributes(
                goods.getGoodsCategoryId(), goods.getGoodsId(), goods.getParentId(), 1);
        List<GoodsAttributeValue> valuesByGoods = new ArrayList<>();
        for (GoodsAttribute a : attributes) {
            if (LEGACY_STORAGE_DURATION_ATTRIBUTE_CODE.equalsIgnoreCase(a.getAttributeCode())) {
                continue;
            }
            List<GoodsAttributeValue> valuesByAttribute = repo.findByAttributeIdAndStatusOrderBySortOrderAsc(a.getId(), 1);
            valuesByGoods.addAll(valuesByAttribute);
        }

        return valuesByGoods.stream().map(goodsAttributeValueMapper::toDto).toList();
    }
}
