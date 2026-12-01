package com.fis.category.entity;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Tổ chức đánh giá sự phù hợp (bảng INSPECTION_ORG) — thử nghiệm / giám định / kiểm định / hiệu chuẩn.
 * Màn Danh mục "Quản lý tổ chức đánh giá sự phù hợp" (docs/danh-muc/danh_muc_TCGD.md).
 *
 * <p>Loại tổ chức chọn nhiều nằm ở bảng con {@link InspectionOrgType}; cột {@code ORG_TYPE} của bảng này
 * là <b>Loại hình cũ, không còn dùng</b> (chờ DROP) nhưng vẫn phải map để entity khớp đủ cột DB.
 * Tài liệu đính kèm lưu qua DOCUMENT_LINK với OBJECT_TYPE = {@code INSPECTION_ORG}.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "INSPECTION_ORG")
@AllArgsConstructor
@NoArgsConstructor
public class InspectionOrg {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_INSPECTION_ORG")
    @SequenceGenerator(sequenceName = "SEQ_INSPECTION_ORG", name = "SEQ_INSPECTION_ORG", allocationSize = 1)
    @Column(name = "INSPECTION_ORG_ID")
    private Long id;

    /** Mã tổ chức = Mã số thuế (khóa nghiệp vụ, không trùng kể cả bản ghi Hết hiệu lực). */
    @Column(name = "TAX_CODE", length = 20, nullable = false, unique = true)
    private String taxCode;

    /** Tên tổ chức — form tối đa 200 ký tự (cột 600 vì Oracle đếm BYTE). */
    @Column(name = "NAME", length = 600, nullable = false)
    private String name;

    @Column(name = "SHORT_NAME", length = 150)
    private String shortName;

    /** Loại hình tổ chức CŨ (chọn 1) — không còn dùng từ 12/10, thay bằng bảng con INSPECTION_ORG_TYPE. */
    @Column(name = "ORG_TYPE", length = 30)
    private String orgType;

    /** Loại tổ chức (khác) — chỉ có giá trị khi tick "Khác". */
    @Column(name = "ORG_TYPE_OTHER", length = 600)
    private String orgTypeOther;

    @Column(name = "ADDRESS", length = 900, nullable = false)
    private String address;

    /** Tỉnh/Thành phố {@code -> SYNC_AREA} (AREA_LEVEL=TINH) — khoá; {@link #province} là tên chép lại để hiển thị/in. */
    @Column(name = "PROVINCE_ID")
    private Long provinceId;

    @Column(name = "PROVINCE", length = 100, nullable = false)
    private String province;

    /** Phường/Xã {@code -> SYNC_AREA} (AREA_LEVEL=XA, cha = {@link #provinceId}); {@link #ward} là tên chép lại. */
    @Column(name = "WARD_ID")
    private Long wardId;

    @Column(name = "WARD", length = 300)
    private String ward;

    @Column(name = "PHONE", length = 20, nullable = false)
    private String phone;

    @Column(name = "EMAIL", length = 100)
    private String email;

    @Column(name = "WEBSITE", length = 100)
    private String website;

    @Column(name = "REPRESENTATIVE", length = 300, nullable = false)
    private String representative;

    @Column(name = "REPRESENTATIVE_ID_NO", length = 20)
    private String representativeIdNo;

    /** Số văn bản / Số GCN đăng ký hoạt động. */
    @Column(name = "REGISTRATION_NO", length = 150)
    private String registrationNo;

    @Column(name = "REGISTRATION_EFFECTIVE_DATE")
    private LocalDate registrationEffectiveDate;

    /** Ngày hết hiệu lực của GCN — độc lập với STATUS. */
    @Column(name = "REGISTRATION_EXPIRY_DATE")
    private LocalDate registrationExpiryDate;

    @Column(name = "FOUNDED_DATE", nullable = false)
    private LocalDate foundedDate;

    @Column(name = "NOTE", length = 1500)
    private String note;

    /** Trạng thái: 1 = Hiệu lực, 0 = Hết hiệu lực (xóa mềm). */
    @Column(name = "STATUS")
    private Integer status;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
