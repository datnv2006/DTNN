package com.fis.category.model.request;

import lombok.Data;

@Data
public class RegulationTypeAttachmentReq {
    private Long linkId;

    private Long documentId;

    private Long objectId;

    private String content;

    private String fileName;
}
