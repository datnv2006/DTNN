package com.fis.configengine.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Response DTO cho DocumentFile
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentFileRes {

    private Long fileId;
    private Long documentId;
    private String fileName;
    private String filePath;
    private Long fileSize;

    /**
     * Trạng thái upload file:
     * - PENDING: Đang chờ upload
     * - COMPLETED: Đã upload thành công
     * - FAILED: Upload thất bại
     */
    private String uploadStatus;

    private String uploadedBy;

    private LocalDateTime uploadedAt;

    /**
     * URL để download file (presigned URL nếu cần)
     */
    private String downloadUrl;
}
