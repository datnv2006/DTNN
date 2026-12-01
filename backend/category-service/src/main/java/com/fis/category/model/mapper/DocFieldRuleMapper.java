package com.fis.category.model.mapper;

import com.fis.category.dto.DocFieldRuleDto;
import com.fis.category.entity.DocFieldRule;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * {@code fieldKey} trên DTO là khoá đã RESOLVE từ {@code DOC_TYPE_FIELD_ID} — không map trực
 * tiếp, set tay ở {@code DocFieldRuleSync} sau khi tra ngược {@code docTypeFieldId}.
 *
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocFieldRuleMapper {

    @Mapping(target = "fieldKey", ignore = true)
    @Mapping(target = "gridKey", ignore = true)
    DocFieldRuleDto toDto(DocFieldRule entity);
}
