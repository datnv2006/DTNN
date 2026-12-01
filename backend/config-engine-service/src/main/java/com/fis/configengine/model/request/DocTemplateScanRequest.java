package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Yêu cầu quét placeholder của một tệp mẫu in.
 *
 * @author system
 * @since 2026-10-05
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocTemplateScanRequest {

    /** Đường dẫn tệp mẫu trên MinIO, vd {@code minio://dtnn-template/phieu-nhap.docx}. */
    private String templatePath;
}
