package com.fis.notify.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.notify.dto.NtfTemplateDto;
import com.fis.notify.entity.NtfTemplate;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface NtfTemplateMapper {

    NtfTemplateDto toDto(NtfTemplate entity);

    List<NtfTemplateDto> toDtos(List<NtfTemplate> entities);

    NtfTemplate toEntity(NtfTemplateDto dto);
}
