package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeListColDto;
import com.fis.category.entity.DocTypeListCol;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeListColMapper {

    DocTypeListColDto toDto(DocTypeListCol entity);

    List<DocTypeListColDto> toDtos(List<DocTypeListCol> entities);
}
