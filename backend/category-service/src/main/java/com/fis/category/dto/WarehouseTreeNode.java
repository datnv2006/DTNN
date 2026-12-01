package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

/**
 * Nút cây danh mục kho (dùng cho endpoint /tree).
 *
 * @author system
 * @since 2026-07-21
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class WarehouseTreeNode {

    private Long id;
    private String code;
    private String name;
    private String whLevel;
    private Long parentId;
    private Integer sortOrder;
    private Integer status;
    /** Bộ/ngành quản lý của nút, tính theo gốc cây (nút Bộ: mã của nó; còn lại: Bộ của gốc). */
    private String ministryCode;

    @Builder.Default
    private List<WarehouseTreeNode> children = new ArrayList<>();
}
