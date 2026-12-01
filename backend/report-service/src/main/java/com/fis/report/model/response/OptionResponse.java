package com.fis.report.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO dùng cho dropdown/select (id + code + name).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OptionResponse {
    private Object id;
    private String code;
    private String name;
    /** Nhóm cha (cho cây danh mục lồng nhiều tầng); null nếu không áp dụng. */
    private Long parentId;
}
