package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeDto;
import com.fis.category.entity.DocType;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-07-28
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeMapper {

    DocTypeDto toDocTypeDto(DocType docType);

    DocType toDocTypeEntity(DocTypeDto docTypeDto);

    List<DocTypeDto> toDocTypeDtos(List<DocType> docTypes);
}
