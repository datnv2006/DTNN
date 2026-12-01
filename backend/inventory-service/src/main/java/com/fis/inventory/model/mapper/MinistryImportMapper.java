package com.fis.inventory.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.inventory.dto.MinistryImportDto;
import com.fis.inventory.entity.StockMovement;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Phần trường phẳng của một phiếu IMPORT sang dòng Nhập hàng Bộ/Ngành. Trường suy từ danh mục khác (Bộ, danh mục, hàng,
 * kho, ĐVT, giá, cờ khóa) không có trên STOCK_MOVEMENT nên bị bỏ qua — {@code MinistryImportAssembler} điền.
 */
@Mapper(config = MapstructConfig.class)
public interface MinistryImportMapper {

    @Mapping(target = "id", source = "movementId")
    @Mapping(target = "importDate", source = "movementDate")
    @Mapping(target = "note", source = "description")
    MinistryImportDto toDto(StockMovement movement);
}
