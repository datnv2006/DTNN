package com.fis.category.model.mapper;

import com.fis.category.dto.GoodsAttributeDto;
import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.entity.GoodsAttribute;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * MapStruct mapper cho GoodsAttribute và GoodsAttributeValue.
 *
 * @author system
 * @since 2026-09-03
 */
@Mapper(config = MapstructConfig.class)
public interface GoodsAttributeMapper {

    GoodsAttributeDto toDto(GoodsAttribute entity);

    GoodsAttribute toEntity(GoodsAttributeDto dto);

    List<GoodsAttributeDto> toDtos(List<GoodsAttribute> entities);

    GoodsAttributeValueDto toValueDto(GoodsAttributeValue entity);

    GoodsAttributeValue toValueEntity(GoodsAttributeValueDto dto);

    List<GoodsAttributeValueDto> toValueDtos(List<GoodsAttributeValue> entities);

    List<GoodsAttributeValue> toValueEntities(List<GoodsAttributeValueDto> dtos);
}
