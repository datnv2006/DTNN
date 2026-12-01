package com.fis.category.model.mapper;

import com.fis.category.dto.GoodsAttributeValueDto;
import com.fis.category.entity.GoodsAttributeValue;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;

@Mapper(config = MapstructConfig.class,
        builder = @Builder(disableBuilder = true)
)
public interface GoodsAttributeValueMapper {
    GoodsAttributeValueDto toDto(GoodsAttributeValue entity);

    GoodsAttributeValue toEntity(GoodsAttributeValueDto dto);
}
