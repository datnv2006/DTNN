package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportConnectionDto;
import com.fis.report.entity.ReportConnection;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportConnectionMapper {

    ReportConnectionDto toDto(ReportConnection entity);

    ReportConnection toEntity(ReportConnectionDto dto);

    List<ReportConnectionDto> toDtos(List<ReportConnection> entities);
}
