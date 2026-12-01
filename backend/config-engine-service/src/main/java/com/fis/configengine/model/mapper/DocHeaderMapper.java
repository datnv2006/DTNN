package com.fis.configengine.model.mapper;

import com.fis.configengine.dto.DocHeaderDto;
import com.fis.configengine.entity.DocHeader;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * Map DocHeader (entity) <-> DocHeaderDto.
 */
@Mapper(config = MapstructConfig.class)
public interface DocHeaderMapper {

    DocHeaderDto toDto(DocHeader entity);

    @Mapping(target = "processKey", ignore = true)
    DocHeader toEntity(DocHeaderDto dto);

    List<DocHeaderDto> toDtos(List<DocHeader> entities);
}
