package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeGridParamDto;
import com.fis.category.entity.DocTypeGridParam;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeGridParamMapper {

    DocTypeGridParamDto toDto(DocTypeGridParam entity);

    List<DocTypeGridParamDto> toDtos(List<DocTypeGridParam> entities);
}
