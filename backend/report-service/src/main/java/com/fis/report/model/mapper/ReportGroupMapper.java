package com.fis.report.model.mapper;

import com.fis.common.config.MapstructConfig;
import com.fis.report.dto.ReportGroupDto;
import com.fis.report.entity.ReportGroup;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper(config = MapstructConfig.class)
public interface ReportGroupMapper {

    ReportGroupDto toDto(ReportGroup entity);

    ReportGroup toEntity(ReportGroupDto dto);

    List<ReportGroupDto> toDtos(List<ReportGroup> entities);
}
