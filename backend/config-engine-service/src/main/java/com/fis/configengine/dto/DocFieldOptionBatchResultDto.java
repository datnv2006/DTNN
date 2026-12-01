package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

/**
 * Kết quả của một ô trong {@code POST /business-minutes/field-options/batch}, cùng thứ tự với item gửi lên.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFieldOptionBatchResultDto {
    private String fieldKey;
    private String gridKey;
    private Map<String, String> params;
    private List<DocFieldOptionDto> options;
    /** Lỗi của riêng ô này (cấu hình sai, nguồn lỗi…); {@code null} khi thành công. */
    private String error;
}
