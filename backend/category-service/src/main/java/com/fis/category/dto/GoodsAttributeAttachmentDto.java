package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa thông tin tệp đính kèm của Thuộc tính hàng hóa.
 *
 * @author system
 * @since 2026-09-04
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsAttributeAttachmentDto {

    /**
     * ID tệp trong bảng DOCUMENT_FILE (nếu đã lưu).
     */
    private Long fileId;

    /**
     * ID tài liệu trong bảng DOCUMENT (nếu đã lưu).
     */
    private Long documentId;

    /**
     * Tên gốc của tệp (ví dụ: Huong_dan_su_dung.pdf).
     */
    private String name;

    /**
     * Kích thước tệp (bytes).
     */
    private Long size;

    /**
     * Khóa lưu trữ trên MinIO/Storage (ví dụ: category/2026/09/04/abc.pdf).
     */
    private String key;

    /**
     * Đường dẫn truy cập / tải về (nếu có).
     */
    private String url;

    /**
     * Kiểu nội dung MIME type (ví dụ: application/pdf).
     */
    private String contentType;

    /**
     * Cột "Nội dung" của bảng File đính kèm (danh-muc-thuoc-tinh-hh.md 20/10) — lưu DOCUMENT.DESCRIPTION.
     */
    private String content;
}
