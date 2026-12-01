package com.fis.integration.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.integration.entity.ItgEndpoint;
import com.fis.integration.model.EndpointConfig;
import com.fis.integration.model.request.EndpointDto;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-07-16
 */
@Mapper(config = MapstructConfig.class)
public interface EndpointMapper {

    ItgEndpoint toEntity(EndpointDto dto);

    EndpointDto toDto(ItgEndpoint entity);

    List<EndpointDto> toDtos(List<ItgEndpoint> entities);

    /** Ánh xạ entity → cấu hình runtime (dùng cho engine, cache). */
    EndpointConfig toConfig(ItgEndpoint entity);
}
