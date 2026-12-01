package com.fis.category.model.mapper;

import com.fis.category.dto.WfColumnSetDto;
import com.fis.category.dto.WfColumnSetItemDto;
import com.fis.category.entity.WfColumnSet;
import com.fis.category.entity.WfColumnSetItem;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;

import java.util.List;

/**
 * @author system
 * @since 2026-08-21
 */
@Mapper(config = MapstructConfig.class)
public interface WfColumnSetMapper {

    /** Entity -> Dto. {@code items} không có nguồn trong entity, service nạp riêng theo id cha. */
    WfColumnSetDto toWfColumnSetDto(WfColumnSet entity);

    WfColumnSetItemDto toWfColumnSetItemDto(WfColumnSetItem entity);

    List<WfColumnSetItemDto> toWfColumnSetItemDtoList(List<WfColumnSetItem> entities);
}
