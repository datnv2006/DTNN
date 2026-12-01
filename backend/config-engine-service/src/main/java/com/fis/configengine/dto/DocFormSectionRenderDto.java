package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Nhóm trường / Section trên form động.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFormSectionRenderDto {
    private String sectionCode;
    private String sectionName;
    private Integer sortOrder;
    private Integer colCount;
    /** Điều kiện hiện khối, cùng ngữ pháp với DOC_TYPE_FIELD.VISIBLE_WHEN. */
    private String visibleWhen;
}
