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
public class DocTypeGridParamDto {

    private Long docTypeGridParamId;
    private String paramName;
    private String fromFieldKey;
    private String fixedValue;
    private Integer sortOrder;
}
