package com.fis.inventory.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.inventory.dto.MinistryExportDto;
import com.fis.inventory.entity.StockMovement;
import org.mapstruct.Mapper;

/**
 * Phần trường phẳng của một phiếu EXPORT sang dòng Xuất hàng Bộ/Ngành. Trường suy từ danh mục khác không có trên
 * STOCK_MOVEMENT nên bị bỏ qua — {@code MinistryExportAssembler} điền.
 */
@Mapper(config = MapstructConfig.class)
public interface MinistryExportMapper {

    MinistryExportDto toDto(StockMovement movement);
}
