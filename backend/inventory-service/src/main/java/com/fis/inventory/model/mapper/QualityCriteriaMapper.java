package com.fis.inventory.model.mapper;

import com.fis.inventory.dto.QualityCriteriaItemDto;
import com.fis.inventory.dto.QualityCriteriaSetDto;
import com.fis.inventory.entity.QualityCriteriaItem;
import com.fis.inventory.entity.QualityCriteriaSet;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/** Map bộ chỉ tiêu + dòng chỉ tiêu (entity) &lt;-&gt; DTO. */
@Mapper(config = MapstructConfig.class)
public interface QualityCriteriaMapper {

    QualityCriteriaSetDto toDto(QualityCriteriaSet entity);

    QualityCriteriaSet toEntity(QualityCriteriaSetDto dto);

    List<QualityCriteriaSetDto> toSetDtos(List<QualityCriteriaSet> entities);

    QualityCriteriaItemDto toDto(QualityCriteriaItem entity);

    QualityCriteriaItem toEntity(QualityCriteriaItemDto dto);

    List<QualityCriteriaItemDto> toItemDtos(List<QualityCriteriaItem> entities);
}
