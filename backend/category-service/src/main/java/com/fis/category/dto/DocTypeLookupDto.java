package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Một cấu hình "lấy dữ liệu ngoài" (tab "Lấy dữ liệu ngoài"): nhập MỘT trường thì gọi API rồi
 * điền NHIỀU trường khác.
 *
 * @author system
 * @since 2026-09-22
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocTypeLookupDto {

    private Long docTypeLookupId;
    private String triggerField;
    private String endpointCode;
    private String onEditMode;
    private String fillMode;
    private Integer status;

    private List<DocTypeLookupMapDto> map;
}
