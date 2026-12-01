package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * DTO màn "Quản lý chứng thư" (DOC_REGISTER).
 *
 * <p>Các trường ghi "CHỈ ĐỌC" do service tra/bơm lúc trả về; FE gửi lên thì bị bỏ qua. Riêng
 * {@link #attachments} là dữ liệu GHI: đúng danh sách tệp mà bản ghi phải có sau khi lưu.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterDto {

    private Long id;

    /** Số hợp đồng (bắt buộc) — chọn từ phân hệ hợp đồng. */
    private String contractNo;
    /** Ngày ký hợp đồng — CHỈ ĐỌC, service tự điền theo Số hợp đồng. */
    private LocalDate contractSignDate;

    /** Mã loại chứng từ (bắt buộc) — {@code DOC_TYPE.DOC_TYPE_CODE}. */
    private String docTypeCode;
    /** Tên loại chứng từ — CHỈ ĐỌC. */
    private String docTypeName;

    /** Số chứng thư / Số phiếu (bắt buộc, tối đa 50 ký tự, không trùng kể cả bản ghi Hết hiệu lực). */
    private String docNo;
    /** Ngày cấp (bắt buộc). */
    private LocalDate docDate;

    /** Chi cục DTNN khu vực — CHỈ ĐỌC: lúc THÊM MỚI service tự điền theo tài khoản đăng nhập, lúc SỬA giữ nguyên. */
    private Long orgUnitId;
    private String orgUnitName;

    /** Điểm kho nhập hàng (không bắt buộc). */
    private Long warehouseId;
    /** Mã / Tên / nhãn "Mã - Tên" của điểm kho — CHỈ ĐỌC. */
    private String warehouseCode;
    private String warehouseName;
    private String warehouseLabel;

    /** Loại hàng (bắt buộc). */
    private Long goodsCategoryId;
    private String goodsCategoryName;
    /** Tên hàng hóa (bắt buộc, phải thuộc Loại hàng đã chọn). */
    private Long goodsId;
    private String goodsName;

    /** Số lượng hàng giám định (tấn). */
    private BigDecimal inspectedQty;

    /** Nhà cung cấp = bên bán hàng (không bắt buộc). */
    private Long supplierId;
    private String supplierName;

    /** Tổ chức giám định (bắt buộc) — TÊN; Danh mục dùng chung loại INSPECTIONORG. */
    private String inspectionOrg;
    /** Tổ chức thử nghiệm — TÊN; cùng nguồn INSPECTIONORG. */
    private String testOrg;
    /** Địa điểm giám định (tối đa 200 ký tự). */
    private String inspectionPlace;

    /** Thời gian giám định — Ngày nhận / Ngày trả. */
    private LocalDate physSampleDate;
    private LocalDate physResultDate;
    /** Chỉ tiêu ATTP — Ngày nhận / Ngày trả. */
    private LocalDate foodSafetySampleDate;
    private LocalDate foodSafetyResultDate;
    /** Ngày đơn vị báo cáo. */
    private LocalDate reportDate;

    /** Gói thầu (tối đa 60 ký tự). */
    private String bidPackage;
    private String note;
    private String description;

    /** Hiệu lực 1 / Hết hiệu lực 0 — CHỈ ĐỌC: thêm mới luôn 1, sửa giữ nguyên, đổi 1→0 chỉ qua thao tác Xóa. */
    private Integer status;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    /** Số tài liệu đính kèm — CHỈ ĐỌC, dùng cho cột "File tài liệu đính kèm" của lưới. */
    private Integer attachmentCount;
    /** Danh sách tệp đính kèm (bắt buộc ≥ 1 khi lưu). */
    private List<DocRegisterAttachmentDto> attachments;
}
