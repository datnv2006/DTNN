package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Tệp đính kèm của kết quả kiểm tra chất lượng. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MinistryQualityCheckAttachmentDto {

    private Long documentId;
    private Long fileId;
    private String content;
    private String fileName;
    private String uploadStatus;
    private String downloadUrl;
}
