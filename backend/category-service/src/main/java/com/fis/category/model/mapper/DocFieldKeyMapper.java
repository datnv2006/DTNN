package com.fis.category.model.mapper;

import com.fis.category.dto.DocFieldKeyDto;
import com.fis.category.entity.DocFieldKey;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocFieldKeyMapper {

    DocFieldKeyDto toDocFieldKeyDto(DocFieldKey entity);

    DocFieldKey toDocFieldKeyEntity(DocFieldKeyDto dto);

    List<DocFieldKeyDto> toDocFieldKeyDtos(List<DocFieldKey> entities);
}
