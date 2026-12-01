package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dữ liệu nhà thầu / nhà cung cấp ({@code SYNC_SUPPLIER}) qua API đồng bộ.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncSupplierDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long supplierId;
    private String supplierCode;
    private String supplierName;
    private String taxCode;
    private String address;
    private String representative;
    private String phone;
    private String bankAccount;
    private String bankName;
    private LocalDateTime syncedAt;
    private Integer status;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}