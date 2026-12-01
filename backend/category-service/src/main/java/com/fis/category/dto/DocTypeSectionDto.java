package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một khối trên form (tab "Khối trên form"). Không mang {@code docTypeId} — luôn nằm lồng
 * trong {@link DocTypeDto#getSections()} của đúng 1 chứng từ.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeSectionDto {

    private Long docTypeSectionId;
    private String sectionCode;
    private String name;
    private Integer sortOrder;
    private String kind;
    private String gridKey;
    private Integer colCount;
    private Integer collapsible;
    private Integer defaultOpen;
    private String visibleWhen;
    private Integer status;
}
