package com.fis.configengine.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * DTO chứa nội dung file và tên file để trả về khi download.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FileDownloadDto {
    private byte[] content;
    private String fileName;
}
