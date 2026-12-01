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
 * DTO Hồ sơ bảo hành / phiếu bảo dưỡng (EQUIPMENT_MAINTENANCE).
 *
 * <p>{@code direction} KHÔNG có ở đây: phân hệ chất lượng luôn ghi {@code NONE}, service ép cứng
 * nên để FE gửi lên chỉ tạo chỗ cho dữ liệu sai.</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class EquipmentMaintenanceDto {

    private Long id;

    /** WARRANTY = hồ sơ bảo hành · MAINTENANCE = phiếu bảo dưỡng. Không đổi được sau khi tạo. */
    private String serviceType;

    /** Mã chứng từ (BBKTBH cho bảo hành) — CHỈ ĐỌC, service suy từ {@code serviceType}. */
    private String docTypeCode;

    /** Số hồ sơ — để trống khi tạo thì service tự sinh (BH-yyyy-nnnn / BD-yyyy-nnnn). */
    private String docNo;
    private LocalDate docDate;
    private LocalDate approvedDate;
    private Integer planYear;
    private String orgUnit;
    /** Số kế hoạch -> PLAN (import-service); FE tự tra số hiệu để hiển thị. */
    private Long planId;
    private Long decisionId;
    /** Số lệnh -> STOCK_ORDER (import-service). */
    private Long orderId;
    private String dispatchNo;
    private String contractNo;
    private LocalDate contractSignDate;

    private Long goodsCategoryId;
    /** Tên loại hàng — CHỈ ĐỌC, service tra từ danh mục; gửi lên bị bỏ qua. */
    private String goodsCategoryName;
    private Long goodsId;
    /** Tên hàng — CHỈ ĐỌC, service tra từ GOODS; bảng không có cột tên hàng. */
    private String goodsName;
    /** Mã hàng (GOODS.GOODS_CODE) — CHỈ ĐỌC; panel THÔNG TIN BẢO HÀNH hiện làm "Mã thiết bị" (md 28/10). */
    private String goodsCode;
    private Long equipmentTypeId;
    private String equipmentCode;
    private String serialNo;
    /** Kiểu quản lý serial: 1 theo lô hàng · 2 theo thiết bị · 3 theo thiết bị và bộ phận (bắt buộc khi Lưu hồ sơ bảo hành). */
    private String serialType;
    /** Số lượng theo lô — chỉ lưu khi {@code serialType = 1}; có nhập thì phải là số nguyên > 0. */
    private Long lotQty;
    /**
     * Bộ phận thiết bị — chỉ lưu khi {@code serialType = 3}. Gửi lên: thay toàn bộ dòng của hồ sơ; dòng bỏ trống cả
     * tên lẫn serial bị bỏ qua. Trả về: luôn là danh sách (rỗng nếu kiểu khác 3).
     */
    private List<EquipmentMaintenancePartDto> parts;

    /** Nút kho được ghi (thường là ngăn/lô). */
    private Long warehouseId;
    /** Các trường dưới — CHỈ ĐỌC, service leo cây kho từ {@code warehouseId}. */
    private Long siteId;
    private String siteName;
    private Long buildingId;
    /** Tên Kho (cấp BUILDING). */
    private String warehouseName;
    private String branchName;
    /** Ngăn / Lô. */
    private String binName;
    /** Thủ kho của Kho. */
    private String keeper;

    private LocalDate importDate;
    private Integer warrantyMonths;
    private LocalDate warrantyStartDate;
    /** Service tự tính = ngày bắt đầu + số tháng khi có đủ 2 giá trị. */
    private LocalDate warrantyEndDate;
    /** NOT_STARTED | ACTIVE | NEAR_EXPIRY | EXPIRED — CHỈ ĐỌC, tính lại theo ngày xem. */
    private String warrantyState;
    /** PERIODIC | INCIDENT | REPAIR. */
    private String warrantyType;
    private String warrantyForm;
    private String warrantyCondition;

    /** Nhà cung cấp thiết bị. */
    private String partnerOrg;
    /** Hãng sản xuất thiết bị (hiển thị trên tab Tra cứu thông tin BH). */
    private String manufacturer;
    /** Năm sản xuất thiết bị (hiển thị trên tab Tra cứu thông tin BH). */
    private String manufactureYear;
    /** Xuất xứ thiết bị (hiển thị trên tab Tra cứu thông tin BH). */
    private String origin;
    /** Đơn vị quản lý sử dụng thiết bị. */
    private String managingOrg;
    /** Đơn vị bảo hành. */
    private String providerOrg;
    private String providerAddress;

    private String defectDesc;
    private String resultDesc;
    private String acceptanceResult;
    private LocalDate serviceFromDate;
    private LocalDate serviceToDate;

    private Integer maintenanceCycleMonths;
    private LocalDate lastMaintenanceDate;
    private LocalDate nextMaintenanceDate;

    private BigDecimal totalQty;
    private BigDecimal unitPrice;
    private String abstractText;
    private String note;
    private String conclusion;
    /** DuThao | ChoDuyet | DaDuyet | TuChoi | DaHuy — CHỈ đổi qua các API gửi duyệt/phê duyệt. */
    private String approvalStatus;
    /** Hình thức gửi duyệt: INTERNAL | EXTERNAL — nhận ở API gửi duyệt. */
    private String signSubmitMode;
    private String extApprovalNo;
    private LocalDate extApprovalDate;

    /**
     * Số lần đã bảo hành của thiết bị — CHỈ ĐỌC, service đếm theo {@code serialNo}.
     * Không có cột trong DB: đếm khi đọc để luôn khớp thực tế.
     */
    private Long serviceCount;

    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;

    // ── Cột của bảng mà DTO chưa lộ ra — bổ sung 2026-09-17 để DTO khớp entity.
    // Chỉ THÊM, không đổi/không xoá nên FE cũ không ảnh hưởng.
    private String basisType;
    private String budgetRelCode;
    private LocalDate deadlineDate;
    private String direction;
    private LocalDate endDate;
    private String issuePlace;
    private String method;
    private String processInstanceId;
    private String processKey;
    private LocalDate startDate;
    private Integer storageDuration;

}
