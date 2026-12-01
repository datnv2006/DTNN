package com.fis.configengine.model.mapper;

import com.fis.configengine.dto.DocSignatureDto;
import com.fis.configengine.entity.DocSignature;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map DocSignature (entity) &lt;-&gt; DocSignatureDto.
 */
@Mapper(config = MapstructConfig.class)
public interface DocSignatureMapper {

    DocSignatureDto toDto(DocSignature entity);

    DocSignature toEntity(DocSignatureDto dto);

    List<DocSignatureDto> toDtos(List<DocSignature> entities);
}
