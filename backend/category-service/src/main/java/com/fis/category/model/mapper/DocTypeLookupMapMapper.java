package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeLookupMapDto;
import com.fis.category.entity.DocTypeLookupMap;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeLookupMapMapper {

    DocTypeLookupMapDto toDto(DocTypeLookupMap entity);

    List<DocTypeLookupMapDto> toDtos(List<DocTypeLookupMap> entities);
}
