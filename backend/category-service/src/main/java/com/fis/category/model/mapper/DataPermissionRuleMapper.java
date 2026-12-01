package com.fis.category.model.mapper;

import com.fis.category.dto.DataPermissionRuleDto;
import com.fis.category.entity.DataPermissionRule;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-08-04
 */
@Mapper(config = MapstructConfig.class)
public interface DataPermissionRuleMapper {

    DataPermissionRuleDto toDataPermissionRuleDto(DataPermissionRule rule);

    DataPermissionRule toDataPermissionRuleEntity(DataPermissionRuleDto dto);

    List<DataPermissionRuleDto> toDataPermissionRuleDtos(List<DataPermissionRule> rules);
}
