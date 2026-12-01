package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng ánh xạ placeholder ↔ trường (tab "Mẫu in").
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTemplateFieldDto {

    private Long docTemplateFieldId;
    private String placeholder;

    /** HEADER|ATTR|SIGNATURE|SYSTEM. */
    private String sourceKind;

    private String fieldKey;

    /** Khác NULL = placeholder nằm trong vùng lặp của lưới này. */
    private String gridKey;

    private String formatPattern;
    private String transform;
    private String defaultText;
    private Integer sortOrder;
    private Integer status;
}
