package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportConfigDto;
import com.fis.report.entity.ReportConfig;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportConfigMapper {

    ReportConfigDto toDto(ReportConfig entity);

    ReportConfig toEntity(ReportConfigDto dto);

    List<ReportConfigDto> toDtos(List<ReportConfig> entities);
}
