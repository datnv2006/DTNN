package com.fis.configengine.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Response DTO cho Document
 * 
 * @author Auto-generated
 * @since 06/02/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentRes {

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

    // Danh sách file đính kèm
    private List<DocumentFileRes> files;
}
