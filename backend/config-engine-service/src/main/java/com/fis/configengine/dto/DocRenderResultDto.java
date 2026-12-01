package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Văn bản đã đóng băng lúc gửi duyệt, lưu trong quản lý văn bản.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class DocRenderResultDto {

    /** ID bản ghi {@code DOCUMENT} vừa tạo. */
    private Long documentId;

    /** ID bản ghi {@code DOCUMENT_FILE} vừa tạo — tải lại qua {@code GET /documents/files/{fileId}/download}. */
    private Long fileId;
}
