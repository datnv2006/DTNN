package com.fis.category.controller;

import com.fis.category.dto.MenuItemDto;
import com.fis.category.model.request.MenuItemFilterRequest;
import com.fis.category.service.MenuItemService;
import com.fis.category.service.SidebarMenuService;
import com.fis.common.model.request.SearchRequest;
import com.fis.core.helper.MessageHelper;
import com.fis.core.http.ResponseBuilder;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Controller quản lý danh mục Menu động (MENU_ITEM & MENU_ITEM_PROCESS).
 *
 * @author system
 * @since 2026-09-24
 */
@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/menu-item")
@Tag(name = "MenuItemController", description = "Quản lý danh mục Menu động")
public class MenuItemController {

    private final MenuItemService menuItemService;
    private final SidebarMenuService sidebarMenuService;
    private final MessageHelper messageHelper;

    @GetMapping("/{id}")
    @Operation(summary = "Lấy chi tiết mục menu theo ID")
    public ResponseEntity<Object> getById(@PathVariable Long id) {
        return ResponseBuilder.ok(menuItemService.getById(id));
    }

    @GetMapping("/by-code/{code}")
    @Operation(summary = "Lấy chi tiết mục menu theo mã")
    public ResponseEntity<Object> getByCode(@PathVariable String code) {
        return ResponseBuilder.ok(menuItemService.getByCode(code));
    }

    @PostMapping("/search")
    @Operation(summary = "Tìm kiếm mục menu (phân trang & bộ lọc)")
    public ResponseEntity<Object> search(@RequestBody SearchRequest<MenuItemFilterRequest> request) {
        return ResponseBuilder.ok(menuItemService.search(request));
    }

    @PostMapping("/create")
    @Operation(summary = "Thêm mới mục menu")
    public ResponseEntity<Object> create(@RequestBody MenuItemDto dto) {
        return ResponseBuilder.ok(menuItemService.create(dto),
                messageHelper.getMessage("menuItem.create.success"));
    }

    @PutMapping("/update")
    @Operation(summary = "Cập nhật mục menu")
    public ResponseEntity<Object> update(@RequestBody MenuItemDto dto) {
        return ResponseBuilder.ok(menuItemService.update(dto),
                messageHelper.getMessage("menuItem.update.success"));
    }

    @DeleteMapping("/delete/{id}")
    @Operation(summary = "Xoá mục menu")
    public ResponseEntity<Object> delete(@PathVariable Long id) {
        menuItemService.delete(id);
        return ResponseBuilder.okMessage(messageHelper.getMessage("menuItem.delete.success"));
    }

    @GetMapping("/roots")
    @Operation(summary = "Danh sách nhóm menu gốc cấp 1 (nguồn chọn nhóm cha)")
    public ResponseEntity<Object> getRootGroups() {
        return ResponseBuilder.ok(menuItemService.getRootGroups());
    }

    @GetMapping("/parent-options")
    @Operation(summary = "Các mục làm NHÓM CHA được (không mở màn nào) — nguồn ô chọn nhóm cha, cây nhiều cấp")
    public ResponseEntity<Object> getParentOptions() {
        return ResponseBuilder.ok(menuItemService.getParentOptions());
    }

    @GetMapping("/tree")
    @Operation(summary = "Cây menu động cho sidebar (chỉ mục đang hiện, kèm quy trình còn hiệu lực)")
    public ResponseEntity<Object> getTree(@RequestParam(name = "moduleCode", required = false) String moduleCode) {
        return ResponseBuilder.ok(menuItemService.getTree(moduleCode));
    }

    @GetMapping("/sidebar")
    @Operation(summary = "Toàn bộ sidebar app DTNN: cây MENU_ITEM + cây báo cáo (report-service), đã lọc quyền")
    public ResponseEntity<Object> getSidebar() {
        return ResponseBuilder.ok(sidebarMenuService.getSidebar());
    }

    @GetMapping("/summary")
    @Operation(summary = "Số liệu tổng kết chân bảng menu")
    public ResponseEntity<Object> getSummary() {
        return ResponseBuilder.ok(menuItemService.getSummary());
    }
}
