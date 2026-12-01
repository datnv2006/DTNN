package com.fis.category.model.mapper;

import com.fis.category.dto.DocTypeGridDto;
import com.fis.category.entity.DocTypeGrid;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Map phần phẳng của lưới. {@code cols}/{@code params} KHÔNG có field tương ứng trên entity
 * (đọc từ bảng khác) — bỏ qua ở đây, set tay ở {@code DocTypeGridSync}.
 *
 * @author system
 * @since 2026-09-22
 */
@Mapper(config = MapstructConfig.class)
public interface DocTypeGridMapper {

    @Mapping(target = "cols", ignore = true)
    @Mapping(target = "params", ignore = true)
    @Mapping(target = "colLeadRowFrom", ignore = true)
    DocTypeGridDto toDto(DocTypeGrid entity);
}
