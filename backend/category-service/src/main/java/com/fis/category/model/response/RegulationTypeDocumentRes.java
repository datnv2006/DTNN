package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO cho 1 bản ghi QCVN/TCVN kèm danh sách tài liệu đính kèm.
 * Dùng riêng cho màn Danh mục QCVN-TCVN, tách biệt khỏi DocumentRes chung.
 * File đính kèm (fileDinhKem) đi qua DOCUMENT_LINK với OBJECT_TYPE='REGULATION_TYPES'.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegulationTypeDocumentRes {

    private Long documentId;
    private String documentNo;
    private String documentName;
    private String documentType;
    private String issueBy;

    private LocalDate issueDate;
    private LocalDate effectiveFrom;
    private LocalDate effectiveTo;

    private Integer status;
    private String description;

    private LocalDateTime createdAt;
    private String createdBy;

    /** Danh sách tài liệu đính kèm (bảng động fileDinhKem) */
    private List<RegulationTypeAttachmentRes> attachments;
}