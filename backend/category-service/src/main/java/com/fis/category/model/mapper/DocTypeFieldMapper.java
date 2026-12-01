package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeFieldDto;
import com.fis.category.entity.DocTypeField;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * {@code params}/{@code dataType} không có field tương ứng trên entity — set
 * tay ở {@code DocTypeFieldSync} (params từ bảng con, dataType đọc kèm từ
 * {@code DOC_FIELD_KEY}).
 *
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeFieldMapper {

    @Mapping(target = "params", ignore = true)
    @Mapping(target = "dataType", ignore = true)
    DocTypeFieldDto toDto(DocTypeField entity);
}
