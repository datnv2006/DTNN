package com.fis.category.model.mapper;

import com.fis.category.dto.RegulationTypeDto;
import com.fis.category.entity.RegulationType;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

@Mapper(config = MapstructConfig.class)
public interface RegulationTypeMapper {

    RegulationTypeDto toRegulationTypeDto(RegulationType regulationType);

    RegulationType toRegulationTypeEntity(RegulationTypeDto regulationTypeDTO);
}
