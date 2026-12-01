package com.fis.category.model.mapper;

import com.fis.category.dto.DocTemplateFieldDto;
import com.fis.category.entity.DocTemplateField;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTemplateFieldMapper {

    DocTemplateFieldDto toDto(DocTemplateField entity);

    List<DocTemplateFieldDto> toDtos(List<DocTemplateField> entities);
}
