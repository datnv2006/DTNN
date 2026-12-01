package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.StockCardDto;
import com.fis.inventory.entity.StockCard;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map StockCard (entity) <-> StockCardDto.
 */
@Mapper(config = MapstructConfig.class)
public interface StockCardMapper {

    StockCardDto toDto(StockCard entity);

    StockCard toEntity(StockCardDto dto);

    List<StockCardDto> toDtos(List<StockCard> entities);
}
