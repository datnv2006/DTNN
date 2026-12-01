package com.fis.category.model.mapper;

import com.fis.category.dto.EndpointConfigDto;
import com.fis.common.config.MapstructConfig;
import com.fis.integration.entity.ItgEndpoint;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-23
 */
@Mapper(config = MapstructConfig.class)
public interface EndpointConfigMapper {

    EndpointConfigDto toDto(ItgEndpoint entity);

    ItgEndpoint toEntity(EndpointConfigDto dto);

    List<EndpointConfigDto> toDtos(List<ItgEndpoint> entities);
}
