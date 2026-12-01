package com.fis.category.model.mapper;

import com.fis.category.dto.GoodsComponentDto;
import com.fis.category.entity.GoodsComponent;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface GoodsComponentMapper {

    @Mapping(source = "componentId", target = "id")
    GoodsComponentDto toDto(GoodsComponent entity);

    List<GoodsComponentDto> toDtos(List<GoodsComponent> entities);
}
