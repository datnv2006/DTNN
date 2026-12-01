package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeFieldParamDto;
import com.fis.category.entity.DocTypeFieldParam;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeFieldParamMapper {

    DocTypeFieldParamDto toDto(DocTypeFieldParam entity);

    List<DocTypeFieldParamDto> toDtos(List<DocTypeFieldParam> entities);
}
