package com.fis.category.service;

import com.fis.category.dto.SidebarMenuNodeDto;

import java.util.List;

/** Sidebar app DTNN: cây {@code MENU_ITEM} + cây báo cáo của report-service, đã lọc quyền. */
public interface SidebarMenuService {

    List<SidebarMenuNodeDto> getSidebar();
}
