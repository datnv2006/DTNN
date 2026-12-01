package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Một dòng bảng File đính kèm: tài liệu đã upload + cột Nội dung (lưu vào DOCUMENT.DESCRIPTION, tối đa 500 ký tự). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryFileRequest {

    /** DOCUMENT.DOCUMENT_ID đã upload qua /documents/upload. */
    private Long documentId;
    private String content;
}
