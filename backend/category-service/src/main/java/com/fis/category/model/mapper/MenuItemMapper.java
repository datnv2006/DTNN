package com.fis.category.model.mapper;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.MenuItemProcessDto;
import com.fis.category.entity.MenuItem;
import com.fis.category.entity.MenuItemProcess;
import com.fis.common.config.MapstructConfig;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

/**
 * @author system
 * @since 2026-09-24
 */
@Mapper(config = MapstructConfig.class)
public interface MenuItemMapper {

    @Mapping(source = "menuItemId", target = "id")
    @Mapping(source = "menuCode", target = "code")
    @Mapping(target = "procs", ignore = true)
    @Mapping(target = "procCount", ignore = true)
    @Mapping(target = "docTypeName", ignore = true)
    @Mapping(target = "children", ignore = true)
    MenuItemDto toDto(MenuItem entity);

    @Mapping(source = "id", target = "menuItemId")
    @Mapping(source = "code", target = "menuCode")
    MenuItem toEntity(MenuItemDto dto);

    List<MenuItemDto> toDtos(List<MenuItem> entities);

    @Mapping(source = "menuItemProcessId", target = "id")
    MenuItemProcessDto toProcessDto(MenuItemProcess entity);

    @Mapping(source = "id", target = "menuItemProcessId")
    MenuItemProcess toProcessEntity(MenuItemProcessDto dto);

    List<MenuItemProcessDto> toProcessDtos(List<MenuItemProcess> entities);

    List<MenuItemProcess> toProcessEntities(List<MenuItemProcessDto> dtos);
}
