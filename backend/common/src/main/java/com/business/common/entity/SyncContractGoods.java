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

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * ĐỒNG BỘ dòng hàng hóa của hợp đồng (bảng {@code SYNC_CONTRACT_GOODS}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_CONTRACT_GOODS")
@AllArgsConstructor
@NoArgsConstructor
public class SyncContractGoods {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_CONTRACT_GOODS")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_CONTRACT_GOODS", name = "SEQ_SYNC_CONTRACT_GOODS", allocationSize = 1)
    @Column(name = "CONTRACT_GOODS_ID")
    private Long contractGoodsId;

    /** Hợp đồng {@code -> SYNC_CONTRACT.CONTRACT_ID} — bắt buộc. */
    @Column(name = "CONTRACT_ID", nullable = false)
    private Long contractId;

    /** Thứ tự dòng trên hợp đồng. */
    @Column(name = "SEQ_NO", precision = 4)
    private Integer seqNo;

    /** Loại hàng hóa {@code -> GOODS_CATEGORY}. */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Tên hàng {@code -> GOODS}. */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    /**
     * Tên hàng ĐÚNG NHƯ ghi trên hợp đồng — có thể chi tiết hơn {@code GOODS.GOODS_NAME}.
     */
    @Column(name = "GOODS_NAME", length = 255)
    private String goodsName;

    /** Năm sản xuất. */
    @Column(name = "MANUFACTURE_YEAR", precision = 4)
    private Integer manufactureYear;

    /** Xuất xứ. */
    @Column(name = "ORIGIN", length = 100)
    private String origin;

    /**
     * Mùa vụ — mã {@code AP_DOMAIN TYPE='CROP_SEASON'}
     */
    @Column(name = "CROP_SEASON", length = 30)
    private String cropSeason;

    /** Đơn giá. */
    @Column(name = "UNIT_PRICE", precision = 18, scale = 2)
    private BigDecimal unitPrice;

    /** Tỷ lệ tấm (vd 15%) — chỉ gạo. */
    @Column(name = "BROKEN_RATIO", length = 50)
    private String brokenRatio;

    /** Đơn vị tính ghi trong hợp đồng — mã {@code AP_DOMAIN TYPE='UNIT'} (tham chiếu mềm). */
    @Column(name = "UOM", length = 30)
    private String uom;

    /** Số lượng. */
    @Column(name = "QUANTITY", precision = 18, scale = 3)
    private BigDecimal quantity;

    /** Số lượng yêu cầu (sheet Tích hợp dòng 33) — cùng ĐVT {@code uom}. */
    @Column(name = "REQUESTED_QTY", precision = 18, scale = 3)
    private BigDecimal requestedQty;

    /**
     * Thành tiền — LẤY NGUYÊN số hệ thống hợp đồng trả về, không tự nhân lại.
     */
    @Column(name = "AMOUNT", precision = 18, scale = 2)
    private BigDecimal amount;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}