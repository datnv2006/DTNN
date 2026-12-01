package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một file của bảng "File tài liệu đính kèm" ở popup Nhập kết quả xử lý sự cố (So-bao-quan.md 21/10).
 *
 * <p>Mỗi file = MỘT {@code DOCUMENT} FE đã upload trước qua {@code POST /documents/upload}, gắn vào dòng nhật ký bằng
 * {@code DOCUMENT_LINK} ({@code OBJECT_TYPE='PRESERVATION_LOG'}, {@code LINK_ROLE='INCIDENT'}). CHỈ ĐỌC — khi lưu FE gửi
 * danh sách id ở {@code PreservationIncidentRequest#documentIds}.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class PreservationIncidentFileDto {

    private Long documentId;
    /** Tệp của document — tải/xem qua {@code /documents/files/{fileId}/download}. */
    private Long fileId;
    private String fileName;
    private Long fileSize;
}
