package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Văn bản đã gán dữ liệu biên bản vào mẫu in (config-field), trả kèm chi tiết biên bản cho popup
 * "Xem văn bản". Luôn là PDF để FE nhúng xem/in ({@code data:application/pdf;base64,...}) trên mọi
 * trình duyệt; tải tệp theo định dạng xuất đã cấu hình (PDF/Word) đi qua {@code /{id}/render}.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocViewDocumentDto {

    /** Tên tệp theo số chứng từ, đuôi .pdf. */
    private String fileName;

    private String contentType;

    /** Nội dung tệp mã hoá Base64. */
    private String base64Content;
}
