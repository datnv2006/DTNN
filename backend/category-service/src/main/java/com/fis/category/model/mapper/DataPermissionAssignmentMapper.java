package com.fis.category.model.mapper;

import com.fis.category.dto.DataPermissionAssignmentDto;
import com.fis.category.entity.DataPermissionAssignment;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-08-04
 */
@Mapper(config = MapstructConfig.class)
public interface DataPermissionAssignmentMapper {

    DataPermissionAssignmentDto toDataPermissionAssignmentDto(DataPermissionAssignment assignment);

    DataPermissionAssignment toDataPermissionAssignmentEntity(DataPermissionAssignmentDto dto);

    List<DataPermissionAssignmentDto> toDataPermissionAssignmentDtos(List<DataPermissionAssignment> assignments);
}
