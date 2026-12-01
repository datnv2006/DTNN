package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.DynamicUpdate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Sổ đăng ký chứng thư — màn "Quản lý chứng thư" (bảng DOC_REGISTER, 30 cột).
 *
 * <p>Danh mục độc lập: KHÔNG treo vào chứng từ nghiệp vụ nào và không có luồng biên bản (không ký số, gửi duyệt, từ chối).
 * Tệp đính kèm nằm ở {@code DOCUMENT_LINK} với {@code OBJECT_TYPE = 'DOC_REGISTER'}. Xóa là xóa MỀM: {@link #status} 1 → 0.</p>
 *
 * <p>{@code @DynamicUpdate}: câu UPDATE chỉ gồm cột đã đổi. Nếu không, một lượt Sửa đã nạp bản ghi lúc còn Hiệu lực sẽ ghi lại
 * CẢ cột {@code STATUS} theo ảnh chụp cũ và "hồi sinh" bản ghi vừa bị xóa mềm ở giao dịch khác.</p>
 */
@Getter
@Setter
@Entity
@DynamicUpdate
@Builder
@Table(name = "DOC_REGISTER")
@AllArgsConstructor
@NoArgsConstructor
public class DocRegister {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_DOC_REGISTER")
    @SequenceGenerator(sequenceName = "SEQ_DOC_REGISTER", name = "SEQ_DOC_REGISTER", allocationSize = 1)
    @Column(name = "DOC_REGISTER_ID")
    private Long docRegisterId;

    /** Số hợp đồng — gốc của cả đợt giám định; nối mềm {@code SYNC_CONTRACT.CONTRACT_NO}, không FK. */
    @Column(name = "CONTRACT_NO", length = 50)
    private String contractNo;

    /** Ngày ký hợp đồng — BE tự điền theo {@link #contractNo}, không nhận từ FE. */
    @Column(name = "CONTRACT_SIGN_DATE")
    private LocalDate contractSignDate;

    /** Loại chứng từ — mã {@code DOC_TYPE.DOC_TYPE_CODE} (Danh mục chứng từ, Hiệu lực). */
    @Column(name = "DOC_TYPE_CODE", length = 50)
    private String docTypeCode;

    /** Loại chứng từ dạng chữ — Chỉ có giá trị khi {@link #docTypeCode} trống: chữ trong file nhập không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị). */
    @Column(name = "DOC_TYPE_NAME", length = 255)
    private String docTypeName;

    /** Số chứng thư / Số phiếu — người dùng nhập tay, duy nhất kể cả bản ghi Hết hiệu lực. */
    @Column(name = "DOC_NO", length = 50, nullable = false)
    private String docNo;

    /** Ngày cấp. */
    @Column(name = "DOC_DATE", nullable = false)
    private LocalDate docDate;

    /** Chi cục DTNN khu vực = SYNC_ORG_UNIT của tài khoản tạo; BE tự điền, không nhận từ FE. */
    @Column(name = "ORG_UNIT_ID")
    private Long orgUnitId;

    /** Điểm kho nhập hàng — nút kho cấp SITE. */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    /** Điểm kho dạng chữ — Chỉ có giá trị khi {@link #warehouseId} trống: chữ trong file nhập không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị). */
    @Column(name = "WAREHOUSE_NAME", length = 255)
    private String warehouseName;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Loại hàng dạng chữ — Chỉ có giá trị khi {@link #goodsCategoryId} trống: chữ trong file nhập không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị). */
    @Column(name = "GOODS_CATEGORY_NAME", length = 255)
    private String goodsCategoryName;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    /** Tên hàng hóa dạng chữ — Chỉ có giá trị khi {@link #goodsId} trống: chữ trong file nhập không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị). */
    @Column(name = "GOODS_NAME", length = 500)
    private String goodsName;

    /** Số lượng hàng giám định (tấn). */
    @Column(name = "INSPECTED_QTY", precision = 18, scale = 3)
    private BigDecimal inspectedQty;

    /** Nhà cung cấp = bên BÁN hàng ({@code SYNC_SUPPLIER}). KHÁC tổ chức giám định. */
    @Column(name = "SUPPLIER_ID")
    private Long supplierId;

    /** Nhà cung cấp dạng chữ — Chỉ có giá trị khi {@link #supplierId} trống: chữ trong file nhập không khớp danh mục (md "Nhập từ file": lưu nguyên giá trị). */
    @Column(name = "SUPPLIER_NAME", length = 500)
    private String supplierName;

    /** Khóa tổ chức giám định ở bảng INSPECTION_ORG — hiện CHƯA dùng (nguồn chọn là AP_DOMAIN INSPECTIONORG, chỉ lưu tên). */
    @Column(name = "INSPECTION_ORG_ID")
    private Long inspectionOrgId;

    /** Tổ chức giám định — TÊN chép lại lúc chọn. */
    @Column(name = "INSPECTION_ORG", length = 255)
    private String inspectionOrg;

    /** Khóa tổ chức thử nghiệm ở bảng INSPECTION_ORG — hiện CHƯA dùng, xem {@link #inspectionOrgId}. */
    @Column(name = "TEST_ORG_ID")
    private Long testOrgId;

    /** Tổ chức thử nghiệm — TÊN chép lại lúc chọn. */
    @Column(name = "TEST_ORG", length = 255)
    private String testOrg;

    /** Địa điểm giám định — form tối đa 200 ký tự (cột 600 BYTE, tiếng Việt ×3). */
    @Column(name = "INSPECTION_PLACE", length = 600)
    private String inspectionPlace;

    /** Thời gian giám định — Ngày nhận. */
    @Column(name = "PHYS_SAMPLE_DATE")
    private LocalDate physSampleDate;

    /** Thời gian giám định — Ngày trả. */
    @Column(name = "PHYS_RESULT_DATE")
    private LocalDate physResultDate;

    /** Chỉ tiêu ATTP — Ngày nhận. */
    @Column(name = "FOOD_SAFETY_SAMPLE_DATE")
    private LocalDate foodSafetySampleDate;

    /** Chỉ tiêu ATTP — Ngày trả. */
    @Column(name = "FOOD_SAFETY_RESULT_DATE")
    private LocalDate foodSafetyResultDate;

    /** Ngày đơn vị gửi báo cáo lên Cục. */
    @Column(name = "REPORT_DATE")
    private LocalDate reportDate;

    /** Gói thầu — form tối đa 60 ký tự (cột 180 BYTE). */
    @Column(name = "BID_PACKAGE", length = 180)
    private String bidPackage;

    @Column(name = "NOTE", length = 1000)
    private String note;

    @Column(name = "DESCRIPTION", length = 500)
    private String description;

    /** Hiệu lực 1 / Hết hiệu lực 0 (xóa mềm). */
    @Column(name = "STATUS", length = 1)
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
