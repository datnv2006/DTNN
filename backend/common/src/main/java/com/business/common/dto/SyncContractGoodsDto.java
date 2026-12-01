package com.business.common.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * DTO truyền tải dòng hàng hóa của hợp đồng ({@code SYNC_CONTRACT_GOODS}) qua API.
 *
 * @author system
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class SyncContractGoodsDto implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long contractGoodsId;
    private Long contractId;
    private Integer seqNo;
    private Long goodsCategoryId;
    private Long goodsId;
    /** Tên hàng ĐÚNG NHƯ ghi trên hợp đồng — có thể chi tiết hơn {@code GOODS.GOODS_NAME}. */
    private String goodsName;
    private Integer manufactureYear;
    private String origin;
    /** Mã mùa vụ — mã {@code AP_DOMAIN TYPE='CROP_SEASON'} (tham chiếu mềm). */
    private String cropSeason;
    private BigDecimal unitPrice;
    private String uom;
    private String brokenRatio;
    private BigDecimal quantity;
    private BigDecimal requestedQty;
    /** Thành tiền — lấy nguyên số hệ thống hợp đồng trả, không tự nhân lại. */
    private BigDecimal amount;
    private String createdBy;
    private LocalDateTime createdAt;
    private String updatedBy;
    private LocalDateTime updatedAt;
}