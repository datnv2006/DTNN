package com.fis.category.model.mapper;

import com.fis.category.dto.GoodsCategoryDto;
import com.fis.category.entity.GoodsCategory;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map GoodsCategory (entity) <-> GoodsCategoryDto.
 */
@Mapper(config = MapstructConfig.class)
public interface GoodsCategoryMapper {

    GoodsCategoryDto toDto(GoodsCategory entity);

    GoodsCategory toEntity(GoodsCategoryDto dto);

    List<GoodsCategoryDto> toDtos(List<GoodsCategory> entities);
}