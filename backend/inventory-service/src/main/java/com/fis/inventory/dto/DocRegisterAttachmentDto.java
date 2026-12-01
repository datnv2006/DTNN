package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một dòng của bảng "FILE TÀI LIỆU ĐÍNH KÈM" (Tên tài liệu + tệp) của chứng thư.
 *
 * <p>Mỗi dòng = MỘT {@code DOCUMENT} đã được FE upload trước qua {@code POST /documents/upload} (kèm Tên tài liệu và tệp),
 * rồi gửi {@link #documentId} sang đây để service gắn vào chứng thư bằng {@code DOCUMENT_LINK}
 * ({@code OBJECT_TYPE='DOC_REGISTER'}, {@code LINK_ROLE='ATTACHMENT'}). Khi GHI chỉ {@link #documentId} và
 * {@link #documentName} được dùng; các trường còn lại chỉ để ĐỌC.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterAttachmentDto {

    /** Id {@code DOCUMENT} đã upload. */
    private Long documentId;
    /** Tên tài liệu — người dùng nhập tay; sửa ở đây thì đổi cả {@code DOCUMENT.DOCUMENT_NAME}. */
    private String documentName;

    /** Tệp của document — CHỈ ĐỌC (tải về qua {@code /documents/files/{fileId}/download}). */
    private Long fileId;
    private String fileName;
    private Long fileSize;
}
