package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * DTO điểm kho của hợp đồng ({@code SYNC_CONTRACT_SITE}).
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncContractSiteDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long contractSiteId;
    private Long contractId;
    private Integer seqNo;
    /** Điểm kho {@code -> WAREHOUSE}; null = chưa khớp được mã nguồn. */
    private Long warehouseId;
    private String siteCode;
    private String siteName;
}
