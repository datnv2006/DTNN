package com.fis.category.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * Bộ cột danh sách của 1 bước quy trình, KÈM danh sách cột đã sắp thứ tự.
 *
 * <p>Runner tra bằng {@code setCode} — giá trị lấy từ {@code flowable:property columnSet} của
 * bước trong BPMN.
 *
 * @author system
 * @since 2026-08-21
 */
@Data
public class WfColumnSetDto {

    private Long id;

    /** Khoá nghiệp vụ = giá trị {@code columnSet} trong BPMN. */
    private String setCode;

    private String name;

    private String description;

    /** Hiệu lực 1/0. */
    private Integer status;

    /** Các cột, đã sắp theo {@code sortOrder} tăng dần. */
    private List<WfColumnSetItemDto> items = new ArrayList<>();
}
