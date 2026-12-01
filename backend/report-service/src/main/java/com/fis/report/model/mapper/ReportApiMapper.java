package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportApiDto;
import com.fis.report.entity.ReportApi;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportApiMapper {

    @Mapping(target = "paramCodes", ignore = true)
    ReportApiDto toDto(ReportApi entity);

    ReportApi toEntity(ReportApiDto dto);

    List<ReportApiDto> toDtos(List<ReportApi> entities);
}
