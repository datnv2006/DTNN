package com.fis.category.model.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsWithAttrResponse {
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
    private List<GoodsAttributeAssignResponse> attributes;

    private List<GoodsAttachmentRes> attachments;
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    @Builder
    public static class GoodsAttachmentRes {
        private Long linkId;
        private Long documentId;
        private String content;   // Nội dung / Trích yếu tài liệu (từ d.description)
        private String fileName;  // Tên file đính kèm (từ d.documentName)
        private String fileUrl;   // Đường dẫn tải file xuống
    }
}
