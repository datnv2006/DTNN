package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportParameterDto;
import com.fis.report.entity.ReportParameter;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportParameterMapper {

    @Mapping(target = "paramConfigs", ignore = true)
    ReportParameterDto toDto(ReportParameter entity);

    ReportParameter toEntity(ReportParameterDto dto);

    List<ReportParameterDto> toDtos(List<ReportParameter> entities);
}
