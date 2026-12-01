package com.fis.category.model.mapper;

import com.fis.category.dto.InspectionOrgDto;
import com.fis.category.entity.InspectionOrg;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * Map InspectionOrg (entity) <-> InspectionOrgDto. {@code orgTypes} và {@code attachments} do service set tay
 * (nằm ở bảng con / DOCUMENT_LINK).
 */
@Mapper(config = MapstructConfig.class)
public interface InspectionOrgMapper {

    InspectionOrgDto toDto(InspectionOrg entity);

    InspectionOrg toEntity(InspectionOrgDto dto);

    List<InspectionOrgDto> toDtos(List<InspectionOrg> entities);
}
