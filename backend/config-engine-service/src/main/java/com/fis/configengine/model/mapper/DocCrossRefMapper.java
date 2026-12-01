package com.fis.configengine.model.mapper;

import com.fis.configengine.dto.DocCrossRefDto;
import com.fis.configengine.entity.DocCrossRef;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/** Map DocCrossRef (entity) &lt;-&gt; DocCrossRefDto. */
@Mapper(config = MapstructConfig.class)
public interface DocCrossRefMapper {

    DocCrossRefDto toDto(DocCrossRef entity);

    DocCrossRef toEntity(DocCrossRefDto dto);

    List<DocCrossRefDto> toDtos(List<DocCrossRef> entities);
}
