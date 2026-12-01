package com.fis.category.model.request;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsWithAttrRequest {
    private Long id;
    private String code;
    private String name;
    private Integer manageSerial;
    private String description;
    private Long goodsCategoryId;
    private Long parentId;
    private String symbol;
    private String uom;
    private String managingLevel;
    /** Quy chuẩn, tiêu chuẩn — khoá tới REGULATION_TYPES. Đổi 2026-09-13 từ chuỗi standardSpec. */
    private Long regulationTypeId;
    private String insuranceGroup;
    private String scope;
    private String riceType;
    private String brokenRate;
    private String preservationMethod;
    private Long storageDuration;
    private Integer sortOrder;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    // Tách riêng danh sách thuộc tính
    private List<GoodsAttrAssignPayload> attributes;

    // Metadata tương ứng với các file trong multipart part "files".
    private List<GoodsAttachmentPayload> attachments;

    @Getter
    @Setter
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GoodsAttachmentPayload {
        private Long linkId;
        private Long documentId;
        private String content;
        private String fileName;
    }
}
