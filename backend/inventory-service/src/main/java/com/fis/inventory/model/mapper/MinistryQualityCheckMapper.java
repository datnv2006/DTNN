package com.fis.inventory.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.inventory.dto.MinistryQualityCheckDto;
import com.fis.inventory.entity.MinistryQualityCheck;
import org.mapstruct.Mapper;

import java.util.List;

/** Map kết quả kiểm tra chất lượng hàng DTQG của bộ, ngành sang DTO. */
@Mapper(config = MapstructConfig.class)
public interface MinistryQualityCheckMapper {

    MinistryQualityCheckDto toDto(MinistryQualityCheck entity);

    MinistryQualityCheck toEntity(MinistryQualityCheckDto dto);

    List<MinistryQualityCheckDto> toDtos(List<MinistryQualityCheck> entities);
}
