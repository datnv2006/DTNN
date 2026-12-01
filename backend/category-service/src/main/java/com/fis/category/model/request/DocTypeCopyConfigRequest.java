package com.fis.category.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Yêu cầu nhân bản cấu hình chứng từ: chép phần cấu hình của {@code sourceCode} sang chứng từ ĐÃ CÓ
 * {@code targetCode} (không tạo chứng từ mới).
 *
 * @author system
 * @since 2026-10-05
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocTypeCopyConfigRequest {

    /** Mã chứng từ gốc. */
    private String sourceCode;

    /** Mã chứng từ đích — Hiệu lực và chưa có cấu hình. */
    private String targetCode;
}
