package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Số liệu tổng hợp cho chân bảng màn danh sách từ điển trường
 * ("Tổng N khoá").
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocFieldKeySummaryDto {

    /** Tổng số khoá trong từ điển, không phụ thuộc bộ lọc đang áp dụng. */
    private long totalCount;
}
