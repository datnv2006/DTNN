package com.fis.category.model.request;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class RegulationTypeReq {
    private Long id;

    private String docCode;

    private String standardType;

    private String standardTypeOther;

    private String symbol;

    private String docName;

    private String goodClassName;

    private String issuerCode;

    private Integer status;

    private String note;

    private LocalDateTime issuedDate;

    private LocalDateTime effectiveDate;

    private String circularNo;

    private LocalDateTime circularEffectiveDate;

    private String circularIssuerCode;

    /** Danh sách tài liệu đính kèm (fileDinhKem)
     *  Gắn qua DOCUMENT_LINK với OBJECT_TYPE='REGULATION_TYPES'
     *  Mỗi phần tử gồm noiDung + tenFile */
    private List<RegulationTypeAttachmentReq> documentLinks;
}
