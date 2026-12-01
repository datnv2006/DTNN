package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dữ liệu hợp đồng đồng bộ ({@code SYNC_CONTRACT}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncContractDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long contractId;
    private String contractNo;
    private LocalDate contractSignDate;
    private String contractName;
    private String bidPackageNo;
    private String bidPackageName;
    private String contractType;
    private String paymentMethod;
    private String authLetterNo;
    private LocalDate authLetterDate;
    private String authLetterSigner;
    private Long supplierId;
    private String supplierName;
    private String repName;
    /** PII — response mặc định mask; DTO giữ raw để service khác (nếu có) tự chính sách. */
    private String repIdNo;
    /** PII như {@code repIdNo} — không ghi log. */
    private LocalDate repIdIssueDate;
    /** PII như {@code repIdNo} — không ghi log. */
    private String repIdIssuePlace;
    private String receiverOrgName;
    private String receiverAddress;
    private String carrierName;
    private String carrierAddress;
    private String decisionNo;
    private LocalDateTime syncedAt;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}