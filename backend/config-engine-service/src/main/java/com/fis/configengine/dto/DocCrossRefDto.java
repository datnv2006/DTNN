package com.fis.configengine.dto;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** DTO Liên kết chéo giữa 2 chứng từ (DOC_CROSS_REF). */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocCrossRefDto {

    private Long crossRefId;
    private Long docHeaderId;
    private Long linkDocHeaderId;
    private String linkDocNo;
    private java.time.LocalDate linkDocDate;
    private String linkType;
    private Integer seqNo;
    private String note;

    // ── Cột của bảng mà DTO chưa lộ ra — bổ sung 2026-09-17 để DTO khớp entity.
    // Chỉ THÊM, không đổi/không xoá nên FE cũ không ảnh hưởng.
    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

}
