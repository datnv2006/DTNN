package com.fis.category.model.mapper;

import com.fis.category.dto.PreservationCriteriaDto;
import com.fis.category.dto.PreservationCriteriaValueDto;
import com.fis.category.entity.PreservationCriteria;
import com.fis.category.entity.PreservationCriteriaValue;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * MapStruct mapper cho PreservationCriteria và PreservationCriteriaValue.
 *
 * @author system
 * @since 2026-09-08
 */
@Mapper(config = MapstructConfig.class)
public interface PreservationCriteriaMapper {

    PreservationCriteriaDto toDto(PreservationCriteria entity);

    PreservationCriteria toEntity(PreservationCriteriaDto dto);

    List<PreservationCriteriaDto> toDtos(List<PreservationCriteria> entities);

    PreservationCriteriaValueDto toValueDto(PreservationCriteriaValue entity);

    PreservationCriteriaValue toValueEntity(PreservationCriteriaValueDto dto);

    List<PreservationCriteriaValueDto> toValueDtos(List<PreservationCriteriaValue> entities);

    List<PreservationCriteriaValue> toValueEntities(List<PreservationCriteriaValueDto> dtos);
}
