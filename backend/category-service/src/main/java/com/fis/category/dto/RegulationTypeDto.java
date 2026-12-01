package com.fis.category.dto;

import com.fis.category.model.response.RegulationTypeAttachmentRes;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegulationTypeDto {
    private Long id;

    private String docCode;

    private String standardType;

    private String standardTypeOther;

    private String symbol;

    private String docName;

    private String goodClassName;

    private String issuerCode;

    private String issuerName;

    private Integer status;

    private String note;

    private LocalDateTime issuedDate;

    private LocalDateTime effectiveDate;
 
    private String circularNo;

    private LocalDateTime circularEffectiveDate;

    private String circularIssuerCode;

    private String circularIssuerName;

    private LocalDateTime updatedAt;

    private String updatedBy;

    private List<RegulationTypeAttachmentRes> documentLinks;

    /** Loai hang hoa - khoa toi GOODS_CATEGORY. Them 2026-09-08, thay dan cho truong chuoi. */
    private Long goodsCategoryId;
}