package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Số liệu tổng kết chân bảng Menu: tổng số mục, số nhóm gốc, số mục mở quy trình, tổng số quy trình.
 *
 * @author system
 * @since 2026-09-24
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MenuItemSummaryDto {

    private long totalItems;
    private long totalRoots;
    private long totalProcessItems;
    private long totalProcesses;
}
