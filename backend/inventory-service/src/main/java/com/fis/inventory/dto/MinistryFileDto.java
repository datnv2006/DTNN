package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một dòng bảng File đính kèm của bản ghi Nhập/Xuất Bộ/Ngành (tên file + cột Nội dung). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryFileDto {
    private Long documentId;
    private Long fileId;
    private String fileName;
    private Long fileSize;
    /** Cột Nội dung của bảng File đính kèm (DOCUMENT.DESCRIPTION). */
    private String content;
}
