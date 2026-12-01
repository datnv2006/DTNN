package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Badge "Cấu hình" ở màn danh sách Danh mục chứng từ (đặc tả mục 15): số khối, số trường đầu
 * form, số lưới, số dòng ánh xạ mẫu in, số cột màn danh sách — tính theo lô cho cả trang kết
 * quả tìm kiếm, không nạp full chi tiết từng dòng.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeConfigCountDto {

    private long sectionCount;

    /** Chỉ đếm trường vùng đầu form (GRID_KEY IS NULL), khớp mảng {@code fields} của draft FE. */
    private long fieldCount;

    private long gridCount;

    private long templateFieldCount;

    private long listColCount;

    /** true = chưa khai đường dẫn mẫu in (DOC_TYPE.TEMPLATE_PATH rỗng) — FE hiện cảnh báo. */
    private boolean missingTemplate;
}
