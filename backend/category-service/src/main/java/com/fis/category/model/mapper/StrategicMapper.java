package com.fis.category.model.mapper;

import com.fis.category.dto.StrategicDto;
import com.fis.category.entity.Strategic;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface StrategicMapper {
    StrategicDto toStrategicDto(Strategic strategic);

    Strategic toStrategicEntity(StrategicDto strategicDto);

    List<StrategicDto> toStrategicDtos(List<Strategic> strategics);
    
}
