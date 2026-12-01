package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * DTO cho mục menu (MENU_ITEM).
 *
 * @author system
 * @since 2026-09-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuItemDto {

    private Long id;
    private String code;
    private String parentCode;
    private String label;
    private String icon;
    private String route;
    private String docTypeCode;
    private String moduleCode;
    private Integer sortOrder;
    private String permission;
    private Integer status;

    /** Danh sách quy trình trong mục menu này (MENU_ITEM_PROCESS). */
    @Builder.Default
    private List<MenuItemProcessDto> procs = new ArrayList<>();

    /** Số quy trình đã gắn (chỉ đọc, tiện cho hiển thị danh sách). */
    private Integer procCount;

    /** Tên loại chứng từ (nếu mở màn danh sách chứng từ). */
    private String docTypeName;

    /** Mục con — chỉ điền ở API cây runtime {@code GET /menu-item/tree}. */
    @Builder.Default
    private List<MenuItemDto> children = new ArrayList<>();

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}
