package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * DTO truyền tải chỉ tiêu chất lượng của hợp đồng ({@code SYNC_CONTRACT_CRITERIA}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncContractCriteriaDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long contractCriteriaId;
    private Long contractId;
    /** {@code null} = chỉ tiêu áp cho CẢ hợp đồng. */
    private Long contractGoodsId;
    private Integer seqNo;
    private String criteriaName;
    /** Yêu cầu chất lượng — giữ nguyên chuỗi bên nguồn trả (vd {@code "<= 14%"}). */
    private String requirement;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}