package com.business.common.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * ĐỒNG BỘ hợp đồng mua hàng DTQG (bảng {@code SYNC_CONTRACT}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_CONTRACT")
@AllArgsConstructor
@NoArgsConstructor
public class SyncContract {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_CONTRACT")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_CONTRACT", name = "SEQ_SYNC_CONTRACT", allocationSize = 1)
    @Column(name = "CONTRACT_ID")
    private Long contractId;

    /** Số hợp đồng — khoá đối soát khi đồng bộ lại (UNIQUE). Cùng kiểu {@code DOC_HEADER.CONTRACT_NO}. */
    @Column(name = "CONTRACT_NO", length = 50, nullable = false, unique = true)
    private String contractNo;

    /** Ngày hợp đồng (ngày ký) — ngày thuần, không có giờ phút. */
    @Column(name = "CONTRACT_SIGN_DATE")
    private LocalDate contractSignDate;

    /** Tên hợp đồng. */
    @Column(name = "CONTRACT_NAME", length = 500)
    private String contractName;

    /** Gói thầu số — theo danh sách tích hợp Quản lý hợp đồng. */
    @Column(name = "BID_PACKAGE_NO", length = 500)
    private String bidPackageNo;

    /** Tên gói thầu khai trong hợp đồng. */
    @Column(name = "BID_PACKAGE_NAME", length = 500)
    private String bidPackageName;

    /** Loại hợp đồng — mã {@code AP_DOMAIN TYPE='CONTRACT_TYPE'} ({@code MUA_BAN}/{@code VAN_CHUYEN}). */
    @Column(name = "CONTRACT_TYPE", length = 20)
    private String contractType;

    /** Hình thức thanh toán theo hợp đồng — mã {@code AP_DOMAIN TYPE='PAYMENT_METHOD'}. */
    @Column(name = "PAYMENT_METHOD", length = 50)
    private String paymentMethod;

    /** Số giấy ủy quyền của bên đến nhận hàng (Phiếu xuất kho — Bên nhận). */
    @Column(name = "AUTH_LETTER_NO", length = 100)
    private String authLetterNo;

    /** Ngày cấp giấy ủy quyền. */
    @Column(name = "AUTH_LETTER_DATE")
    private LocalDate authLetterDate;

    /** Người ký giấy ủy quyền. */
    @Column(name = "AUTH_LETTER_SIGNER", length = 255)
    private String authLetterSigner;

    /** Nhà cung cấp {@code -> SYNC_SUPPLIER.SUPPLIER_ID} — raw Long, nullable. */
    @Column(name = "SUPPLIER_ID")
    private Long supplierId;

    /**
     * Tên nhà cung cấp ĐÚNG NHƯ hệ thống hợp đồng trả trên hợp đồng này.
     */
    @Column(name = "SUPPLIER_NAME", length = 255)
    private String supplierName;

    /** Họ tên người đại diện bên cung cấp ký hợp đồng. */
    @Column(name = "REP_NAME", length = 150)
    private String repName;

    /**
     * Số CCCD người đại diện — <b>PII</b>.
     */
    @Column(name = "REP_ID_NO", length = 20)
    private String repIdNo;

    /** Ngày cấp CCCD người đại diện — <b>PII</b> như {@code repIdNo} (sheet Tích hợp dòng 7). */
    @Column(name = "REP_ID_ISSUE_DATE")
    private LocalDate repIdIssueDate;

    /** Nơi cấp CCCD người đại diện — <b>PII</b> như {@code repIdNo} (sheet Tích hợp dòng 8). */
    @Column(name = "REP_ID_ISSUE_PLACE", length = 255)
    private String repIdIssuePlace;

    /** Đơn vị (bên nhận) đúng như nguồn trả (sheet Tích hợp dòng 9). */
    @Column(name = "RECEIVER_ORG_NAME", length = 255)
    private String receiverOrgName;

    /** Địa chỉ (bên nhận) (sheet Tích hợp dòng 10). */
    @Column(name = "RECEIVER_ADDRESS", length = 500)
    private String receiverAddress;

    /** Đơn vị vận chuyển đúng như nguồn trả (sheet Tích hợp dòng 31). */
    @Column(name = "CARRIER_NAME", length = 255)
    private String carrierName;

    /** Địa chỉ đơn vị vận chuyển (sheet Tích hợp dòng 32). */
    @Column(name = "CARRIER_ADDRESS", length = 500)
    private String carrierAddress;

    /** Số QĐ/công văn giao kế hoạch mà Quản lý hợp đồng trả kèm (sheet Tích hợp dòng 27) — bản sao số, không FK. */
    @Column(name = "DECISION_NO", length = 50)
    private String decisionNo;

    /** Lần đồng bộ gần nhất. */
    @Column(name = "SYNCED_AT")
    private LocalDateTime syncedAt;

    /** Hiệu lực 1 / Hết hiệu lực 0 — bên nguồn huỷ/thanh lý thì đặt 0, KHÔNG xoá dòng (CHECK IN (0,1)). */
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