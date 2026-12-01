package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.OpeningStockDto;
import com.fis.inventory.entity.OpeningStock;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map Tồn kho ban đầu Bộ/Ngành (entity) &lt;-&gt; DTO. Trường suy ra (Bộ/Ngành, Danh mục, ĐVT, Giá trị, tên…) không
 * có trên entity nên MapStruct bỏ qua ({@code unmappedTargetPolicy=IGNORE}); service tự điền.
 */
@Mapper(config = MapstructConfig.class)
public interface OpeningStockMapper {

    OpeningStockDto toDto(OpeningStock entity);

    List<OpeningStockDto> toDtos(List<OpeningStock> entities);

    OpeningStock toEntity(OpeningStockDto dto);
}
