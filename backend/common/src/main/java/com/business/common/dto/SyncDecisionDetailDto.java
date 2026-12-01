package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dòng giao kho của quyết định ({@code SYNC_DECISION_DETAIL}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncDecisionDetailDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long decisionDetailId;
    private Long decisionId;
    private Integer seqNo;
    private Long warehouseId;
    private Long goodsCategoryId;
    private Long goodsId;
    private BigDecimal quantity;
    private String uom;
    private String provinceCode;
    private String communeCode;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}