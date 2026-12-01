package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.StockLedgerDto;
import com.fis.inventory.entity.StockLedger;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map StockLedger (entity) <-> StockLedgerDto.
 */
@Mapper(config = MapstructConfig.class)
public interface StockLedgerMapper {

    StockLedgerDto toDto(StockLedger entity);

    StockLedger toEntity(StockLedgerDto dto);

    List<StockLedgerDto> toDtos(List<StockLedger> entities);
}
