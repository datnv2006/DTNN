package com.fis.category.model.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO cho 1 dong tai lieu dinh kem cua QCVN/TCVN.
 * Map tu DOCUMENT_LINK (OBJECT_TYPE=REGULATION_TYPES) + DOCUMENT:
 *   noiDung <- DOCUMENT.DESCRIPTION   (noi dung / mo ta tai lieu)
 *   tenFile <- DOCUMENT.DOCUMENT_NAME (ten file dinh kem)
 *
 * Thiet ke theo mo hinh 3 bang DOCUMENT / DOCUMENT_LINK / DOCUMENT_FILE,
 * khong su dung DOC_FILE cu.
 *
 * objectId dung noi bo de group attachments theo RegulationType.id (service layer),
 * khong tra ra FE (co the an qua @JsonIgnore neu can).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegulationTypeAttachmentRes {

    /** ID cua DOCUMENT_LINK - de FE xac dinh dong khi sua/xoa */
    private Long linkId;

    /** ID cua DOCUMENT tuong ung */
    private Long documentId;

    /** DOCUMENT_LINK.OBJECT_ID - dung de group theo regulation type, khong tra FE */
    private Long objectId;

    /** Noi dung tai lieu - lay tu DOCUMENT.DESCRIPTION */
    private String content;

    /** Ten file dinh kem - lay tu DOCUMENT.DOCUMENT_NAME */
    private String fileName;

    /** Dung luong file (bytes) - lay tu DOCUMENT_FILE */
    private Long fileSize;

    public RegulationTypeAttachmentRes(Long linkId, Long documentId, Long objectId, String content, String fileName) {
        this.linkId = linkId;
        this.documentId = documentId;
        this.objectId = objectId;
        this.content = content;
        this.fileName = fileName;
    }
}