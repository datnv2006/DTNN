package com.fis.category.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO Tổ chức đánh giá sự phù hợp (INSPECTION_ORG).
 *
 * <p>Không dùng Bean Validation: mọi kiểm tra nằm trong service để thông báo lỗi có tên trường thống nhất
 * ("Vui lòng nhập: {tên trường}") cho cả đường nhập tay lẫn import Excel.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class InspectionOrgDto {

    private Long id;

    /** Mã tổ chức = Mã số thuế. */
    private String taxCode;
    private String name;
    private String shortName;

    /** Loại tổ chức chọn nhiều — mã AP_DOMAIN TYPE=ORGANIZATION_TYPE (0 Thử nghiệm / 1 Giám định / 2 Kiểm định / 3 Hiệu chuẩn / 4 Khác). */
    private List<String> orgTypes;
    /** Loại tổ chức (khác) — chỉ giữ khi orgTypes có "4" (Khác; mã cũ "Khac"). */
    private String orgTypeOther;

    private String representative;
    private String representativeIdNo;

    /**
     * Tỉnh/Thành phố và Phường/Xã theo danh mục địa bàn {@code SYNC_AREA}: khoá là {@code provinceId}/{@code wardId},
     * tên chép lại để hiển thị/in. Client gửi ID hoặc chỉ gửi TÊN (form cũ, import Excel) — service tra ra cả hai.
     */
    private Long provinceId;
    private String province;
    private Long wardId;
    private String ward;
    private String address;

    private String phone;
    private String email;
    private String website;

    /** Số văn bản / Số GCN đăng ký hoạt động. */
    private String registrationNo;
    private LocalDate registrationEffectiveDate;
    private LocalDate registrationExpiryDate;
    private LocalDate foundedDate;

    private String note;

    /** 1 = Hiệu lực, 0 = Hết hiệu lực. Chỉ đổi qua thao tác Xóa (hoặc cột Trạng thái khi import). */
    private Integer status;

    /** Bảng tài liệu đính kèm (Nội dung + Tên file). */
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
        /** Cột "Nội dung" của dòng tài liệu. */
        private String content;
        private String fileName;
        /** Khóa lưu trữ do endpoint upload trả về (StoredObject.fullKey). */
        private String fileUrl;
        private Long fileSize;
        private String contentType;

        // Chấp nhận tên trường thay thế từ client (cùng hợp đồng với GoodsCategoryDto.AttachmentDto).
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
