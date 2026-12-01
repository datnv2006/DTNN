package com.fis.category.dto;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO Danh mục loại hàng hóa (GOODS_CATEGORY).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class GoodsCategoryDto {
    private Long id;

    // Mã nhập tay khi Thêm mới (md danh-muc-loai-hang.md 21/10), không đổi được khi Cập nhật.
    @Size(max = 50, message = "{goodsCategory.validation.categoryCode.maxLength}")
    private String categoryCode;

    private String categoryName;

    private String goodsClassName;

    public String getCategoryName() {
        return categoryName != null && !categoryName.isBlank() ? categoryName : goodsClassName;
    }

    public void setCategoryName(String categoryName) {
        this.categoryName = categoryName;
        this.goodsClassName = categoryName;
    }

    public String getGoodsClassName() {
        return goodsClassName != null && !goodsClassName.isBlank() ? goodsClassName : categoryName;
    }

    public void setGoodsClassName(String goodsClassName) {
        this.goodsClassName = goodsClassName;
        this.categoryName = goodsClassName;
    }

    public static class GoodsCategoryDtoBuilder {
        public GoodsCategoryDtoBuilder goodsClassName(String goodsClassName) {
            this.goodsClassName = goodsClassName;
            this.categoryName = goodsClassName;
            return this;
        }

        public GoodsCategoryDtoBuilder categoryName(String categoryName) {
            this.categoryName = categoryName;
            this.goodsClassName = categoryName;
            return this;
        }
    }

    @Size(max = 255, message = "{goodsCategory.validation.ministryCode.maxLength}")
    private String ministryCode;

    @Size(max = 1000, message = "{goodsCategory.validation.description.maxLength}")
    private String description;
    private Integer status;

    // Mục đích: mã AP_DOMAIN TYPE=PURPOSE (BAO_QUAN/DU_TRU/KHAC). Bắt buộc.
    private String purpose;

    // Mục đích (Khác): bắt buộc và tối đa 100 ký tự khi purpose = KHAC; ngược lại luôn null.
    private String purposeOther;

    // UI cần hiển thị tên Bộ/ngành, ta trả thêm trường này bằng cách set tay ở Service
    private String ministryName;

    // Multiselect Bộ/ngành (mảng các mã bộ/ngành, VD: ["BTC", "BQP"])
    private List<String> ministryCodes;

    // Bảng tài liệu đính kèm doclist (nội dung + tên file)
    private List<AttachmentDto> attachments;

    private LocalDateTime createdAt;
    private String createdBy;
    private LocalDateTime updatedAt;
    private String updatedBy;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AttachmentDto {
        private Long linkId;
        private Long documentId;
        private Long fileId;
        private String content;
        private String fileName;
        private String fileUrl;
        private Long fileSize;
        private String contentType;

        // Backward compatibility and flexible JSON mappings
        public String getName() { return fileName; }
        public void setName(String name) { this.fileName = name; }
        public String getUrl() { return fileUrl; }
        public void setUrl(String url) { this.fileUrl = url; }
        public Long getSize() { return fileSize; }
        public void setSize(Long size) { this.fileSize = size; }
        public String getKey() { return getUrl(); }
        public void setKey(String key) { this.fileUrl = key; }
    }
}