package com.fis.category.dto;

import lombok.*;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarehouseAttachmentDto {
    private Long id;
    private Long warehouseId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private String createdBy;
    private LocalDateTime createdAt;
}
