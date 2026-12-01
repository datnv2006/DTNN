package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeSectionDto;
import com.fis.category.entity.DocTypeSection;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeSectionMapper {

    DocTypeSectionDto toDto(DocTypeSection entity);

    List<DocTypeSectionDto> toDtos(List<DocTypeSection> entities);
}
