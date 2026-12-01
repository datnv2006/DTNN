package com.fis.category.model.mapper;

import com.fis.category.dto.GoodsDto;
import com.fis.category.entity.Goods;
import com.fis.category.model.request.GoodsWithAttrRequest;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Builder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map Goods (entity) <-> GoodsDto.
 */
@Mapper(config = MapstructConfig.class,
        builder = @Builder(disableBuilder = true)
)
public interface GoodsMapper {

    @Mapping(source = "goodsId", target = "id")
    @Mapping(source = "goodsCode", target = "code")
    @Mapping(source = "goodsName", target = "name")
    GoodsDto toDto(Goods entity);

    @Mapping(source = "id", target = "goodsId")
    @Mapping(source = "code", target = "goodsCode")
    @Mapping(source = "name", target = "goodsName")
    Goods toEntity(GoodsDto dto);

    @Mapping(source = "id", target = "goodsId")
    @Mapping(source = "code", target = "goodsCode")
    @Mapping(source = "name", target = "goodsName")
    Goods payloadToEntity(GoodsWithAttrRequest payload);

    List<GoodsDto> toDtos(List<Goods> entities);
}
