package com.fis.category.model.mapper;

import com.fis.category.dto.WarehouseDto;
import com.fis.category.entity.Warehouse;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-07-21
 */
@Mapper(config = MapstructConfig.class)
public interface WarehouseMapper {

    WarehouseDto toWarehouseDto(Warehouse warehouse);

    Warehouse toWarehouseEntity(WarehouseDto warehouseDto);

    List<WarehouseDto> toWarehouseDtos(List<Warehouse> warehouses);
}
