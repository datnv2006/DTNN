package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeLookupMapDto {

    private Long docTypeLookupMapId;
    private String jsonPath;
    private String fieldKey;
    private String transform;
    private Integer sortOrder;
    private Integer status;
}
