package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportTemplateDto;
import com.fis.report.entity.ReportTemplate;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportTemplateMapper {

    ReportTemplateDto toDto(ReportTemplate entity);

    ReportTemplate toEntity(ReportTemplateDto dto);

    List<ReportTemplateDto> toDtos(List<ReportTemplate> entities);
}
