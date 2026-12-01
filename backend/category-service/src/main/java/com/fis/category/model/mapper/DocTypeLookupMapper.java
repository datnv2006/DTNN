package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeLookupDto;
import com.fis.category.entity.DocTypeLookup;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeLookupMapper {

    @Mapping(target = "map", ignore = true)
    DocTypeLookupDto toDto(DocTypeLookup entity);
}
