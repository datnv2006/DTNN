package com.fis.category.model.mapper;

import com.fis.category.dto.DossierTypeDto;
import com.fis.category.entity.DossierType;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-07-28
 */
@Mapper(config = MapstructConfig.class)
public interface DossierTypeMapper {

    DossierTypeDto toDossierTypeDto(DossierType dossierType);

    DossierType toDossierTypeEntity(DossierTypeDto dossierTypeDto);

    List<DossierTypeDto> toDossierTypeDtos(List<DossierType> dossierTypes);
}
