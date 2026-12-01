package com.fis.category.service;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.dto.MenuItemSummaryDto;
import com.fis.category.model.request.MenuItemFilterRequest;
import com.fis.common.model.request.SearchRequest;
import com.fis.common.model.response.PageableResponse;

import java.util.List;

/**
 * Service quản lý danh mục Menu động (MENU_ITEM & MENU_ITEM_PROCESS).
 *
 * @author system
 * @since 2026-09-24
 */
public interface MenuItemService {

    MenuItemDto getById(Long id);

    MenuItemDto getByCode(String code);

    PageableResponse<MenuItemDto> search(SearchRequest<MenuItemFilterRequest> request);

    MenuItemDto create(MenuItemDto dto);

    MenuItemDto update(MenuItemDto dto);

    void delete(Long id);

    List<MenuItemDto> getRootGroups();

    /** Mọi mục làm nhóm cha được: không mở chứng từ, không có ROUTE, không có tổ hợp quy trình. */
    List<MenuItemDto> getParentOptions();

    MenuItemSummaryDto getSummary();

    /**
     * Cây menu NHIỀU cấp cho sidebar người dùng cuối: chỉ mục đang hiện (STATUS khác 0), mỗi mục kèm con,
     * mục con kèm các tổ hợp quy trình còn hiệu lực.
     *
     * @param moduleCode lọc theo phân hệ; rỗng = mọi phân hệ
     */
    List<MenuItemDto> getTree(String moduleCode);
}
