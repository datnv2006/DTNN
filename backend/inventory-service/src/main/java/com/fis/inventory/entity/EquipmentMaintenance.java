package com.fis.inventory.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Hồ sơ bảo hành / phiếu bảo dưỡng vật tư - thiết bị (bảng EQUIPMENT_MAINTENANCE).
 *
 * <p>Một bảng phục vụ HAI nghiệp vụ, tách bằng {@code SERVICE_TYPE}: {@code WARRANTY} là hồ sơ
 * bảo hành, {@code MAINTENANCE} là phiếu bảo dưỡng. Cách tách này giống {@code BUSINESS_MINUTES}
 * dùng {@code DOC_TYPE_CODE} cho nhiều loại biên bản.</p>
 *
 * <p>{@code DIRECTION} có CHECK ('IMPORT','EXPORT','NONE'); chứng từ của phân hệ chất lượng
 * không thuộc chiều nhập hay xuất nên service ép cứng {@code NONE} — FE không gửi trường này.</p>
 *
 * <p>Mỗi LẦN bảo hành/sửa chữa là MỘT bản ghi riêng, nối với nhau qua {@code SERIAL_NO} (hoặc
 * {@code EQUIPMENT_CODE}) của cùng thiết bị — không có bảng lịch sử tách riêng.</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "EQUIPMENT_MAINTENANCE")
@AllArgsConstructor
@NoArgsConstructor
public class EquipmentMaintenance {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_EQUIPMENT_MAINTENANCE")
    @SequenceGenerator(
            sequenceName = "SEQ_EQUIPMENT_MAINTENANCE",
            name = "SEQ_EQUIPMENT_MAINTENANCE",
            allocationSize = 1)
    @Column(name = "EQUIPMENT_MAINTENANCE_ID")
    private Long equipmentMaintenanceId;

    // ----- Khối chứng từ dùng chung -----

    /** IMPORT | EXPORT | NONE — phân hệ chất lượng luôn ghi NONE (ép ở tầng service). */
    @Column(name = "DIRECTION", length = 20, nullable = false)
    private String direction;

    /**
     * Mã chứng từ -> DOC_TYPE.DOC_TYPE_CODE. Bảo hành = BBKTBH; bảo dưỡng CHƯA có mã (database-design
     * B9a) nên để null. Service suy từ {@code SERVICE_TYPE}, FE không gửi.
     */
    @Column(name = "DOC_TYPE_CODE", length = 50)
    private String docTypeCode;

    @Column(name = "DOC_NO", length = 50, nullable = false)
    private String docNo;

    @Column(name = "DOC_DATE")
    private LocalDate docDate;

    @Column(name = "APPROVED_DATE")
    private LocalDate approvedDate;

    @Column(name = "PLAN_YEAR")
    private Integer planYear;

    @Column(name = "ORG_UNIT", length = 255)
    private String orgUnit;

    @Column(name = "BUDGET_REL_CODE", length = 20)
    private String budgetRelCode;

    @Column(name = "ISSUE_PLACE", length = 255)
    private String issuePlace;

    @Column(name = "METHOD", length = 30)
    private String method;

    @Column(name = "PLAN_ID")
    private Long planId;

    @Column(name = "DECISION_ID")
    private Long decisionId;

    @Column(name = "ORDER_ID")
    private Long orderId;

    @Column(name = "DISPATCH_NO", length = 50)
    private String dispatchNo;

    @Column(name = "CONTRACT_NO", length = 50)
    private String contractNo;

    @Column(name = "CONTRACT_SIGN_DATE")
    private LocalDate contractSignDate;

    /** Nhà cung cấp thiết bị. */
    @Column(name = "PARTNER_ORG", length = 255)
    private String partnerOrg;

    @Column(name = "BASIS_TYPE", length = 20)
    private String basisType;

    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    @Column(name = "GOODS_ID")
    private Long goodsId;

    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    @Column(name = "TOTAL_QTY", precision = 18, scale = 3)
    private BigDecimal totalQty;

    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    @Column(name = "START_DATE")
    private LocalDate startDate;

    @Column(name = "END_DATE")
    private LocalDate endDate;

    @Column(name = "DEADLINE_DATE")
    private LocalDate deadlineDate;

    @Column(name = "STORAGE_DURATION")
    private Integer storageDuration;

    /** Trích yếu — `abstract` là từ khóa Java nên field đặt `abstractText`. */
    @Column(name = "ABSTRACT", length = 1000)
    private String abstractText;

    @Lob
    @Column(name = "NOTE")
    private String note;

    @Lob
    @Column(name = "CONCLUSION")
    private String conclusion;

    @Column(name = "APPROVAL_STATUS", length = 30)
    private String approvalStatus;

    @Column(name = "SIGN_SUBMIT_MODE", length = 20)
    private String signSubmitMode;

    /** Số văn bản phê duyệt bên ngoài — md bao-hanh-vt-tb.md dòng 135: tối đa 100 ký tự (cột nới 50→100 ở migrate-261029). */
    @Column(name = "EXT_APPROVAL_NO", length = 100)
    private String extApprovalNo;

    @Column(name = "EXT_APPROVAL_DATE")
    private LocalDate extApprovalDate;

    @Column(name = "PROCESS_KEY", length = 255)
    private String processKey;

    @Column(name = "PROCESS_INSTANCE_ID", length = 64)
    private String processInstanceId;

    // ----- Khối riêng của bảo hành / bảo dưỡng -----

    /** WARRANTY = hồ sơ bảo hành · MAINTENANCE = phiếu bảo dưỡng. */
    @Column(name = "SERVICE_TYPE", length = 20)
    private String serviceType;

    @Column(name = "EQUIPMENT_TYPE_ID")
    private Long equipmentTypeId;

    @Column(name = "EQUIPMENT_CODE", length = 50)
    private String equipmentCode;

    @Column(name = "SERIAL_NO", length = 100)
    private String serialNo;

    /**
     * Kiểu quản lý serial (bao-hanh-vt-tb.md 28/10): 1 theo lô hàng · 2 theo thiết bị · 3 theo thiết bị và bộ phận
     * (mã AP_DOMAIN TYPE=SERIAL_TYPE, tham chiếu mềm). Hồ sơ cũ để null.
     */
    @Column(name = "SERIAL_TYPE", length = 1)
    private String serialType;

    /** Số lượng theo lô — chỉ có nghĩa khi {@code SERIAL_TYPE = 1}; service xóa về null với kiểu khác. */
    @Column(name = "LOT_QTY", precision = 12)
    private Long lotQty;

    @Column(name = "IMPORT_DATE")
    private LocalDate importDate;

    @Column(name = "WARRANTY_MONTHS")
    private Integer warrantyMonths;

    @Column(name = "WARRANTY_START_DATE")
    private LocalDate warrantyStartDate;

    @Column(name = "WARRANTY_END_DATE")
    private LocalDate warrantyEndDate;

    /** CON_HAN | SAP_HET | HET_HAN — service tính lại từ WARRANTY_END_DATE khi ghi. */
    @Column(name = "WARRANTY_STATE", length = 20)
    private String warrantyState;

    @Column(name = "WARRANTY_TYPE", length = 20)
    private String warrantyType;

    @Column(name = "WARRANTY_FORM", length = 30)
    private String warrantyForm;

    @Lob
    @Column(name = "WARRANTY_CONDITION")
    private String warrantyCondition;

    /** Hãng sản xuất / đơn vị quản lý thiết bị. */
    @Column(name = "MANAGING_ORG", length = 255)
    private String managingOrg;

    /** Đơn vị nhận bảo hành. */
    @Column(name = "PROVIDER_ORG", length = 255)
    private String providerOrg;

    @Column(name = "PROVIDER_ADDRESS", length = 500)
    private String providerAddress;

    @Lob
    @Column(name = "DEFECT_DESC")
    private String defectDesc;

    @Lob
    @Column(name = "RESULT_DESC")
    private String resultDesc;

    @Column(name = "ACCEPTANCE_RESULT", length = 100)
    private String acceptanceResult;

    @Column(name = "SERVICE_FROM_DATE")
    private LocalDate serviceFromDate;

    @Column(name = "SERVICE_TO_DATE")
    private LocalDate serviceToDate;

    @Column(name = "MAINTENANCE_CYCLE_MONTHS")
    private Integer maintenanceCycleMonths;

    @Column(name = "LAST_MAINTENANCE_DATE")
    private LocalDate lastMaintenanceDate;

    @Column(name = "NEXT_MAINTENANCE_DATE")
    private LocalDate nextMaintenanceDate;

    // ----- Audit (§6: 4 cột, set thủ công) -----

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
