package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

/**
 * Văn bản đã gán dữ liệu vào mẫu, còn nằm trong bộ nhớ — chưa lưu MinIO, chưa ghi vào quản lý
 * văn bản. Dùng cho xem trước và làm đầu vào cho bước lưu khi gửi duyệt.
 */
@Getter
@AllArgsConstructor
public class DocRenderedFileDto {

    private final byte[] content;

    /** Tên tệp theo số chứng từ, đuôi theo {@code DOC_TYPE.OUTPUT_FORMAT} (.docx / .pdf). */
    private final String fileName;
}
