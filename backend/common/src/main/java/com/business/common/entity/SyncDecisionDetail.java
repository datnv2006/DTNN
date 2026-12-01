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
 * ĐỒNG BỘ dòng giao kho x hàng x số lượng của quyết định (bảng {@code SYNC_DECISION_DETAIL}).
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_DECISION_DETAIL")
@AllArgsConstructor
@NoArgsConstructor
public class SyncDecisionDetail {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_DECISION_DETAIL")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_DECISION_DETAIL", name = "SEQ_SYNC_DECISION_DETAIL", allocationSize = 1)
    @Column(name = "DECISION_DETAIL_ID")
    private Long decisionDetailId;

    /** Quyết định {@code -> SYNC_DECISION.DECISION_ID}. */
    @Column(name = "DECISION_ID", nullable = false)
    private Long decisionId;

    /** Thứ tự dòng trong quyết định. */
    @Column(name = "SEQ_NO")
    private Integer seqNo;

    /** Kho giao hàng {@code -> WAREHOUSE.WAREHOUSE_ID} — nút sâu nhất bên nguồn ghi. */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    /** Loại hàng {@code -> GOODS_CATEGORY}. */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Tên hàng {@code -> GOODS}. */
    @Column(name = "GOODS_ID")
    private Long goodsId;

    /** Tổng số lượng theo quyết định (sheet "Tổng số lượng nhập" cho cả quyết định xuất). */
    @Column(name = "QUANTITY", precision = 18, scale = 3)
    private BigDecimal quantity;

    /** Đơn vị tính — mã {@code AP_DOMAIN TYPE='UNIT'} (tham chiếu mềm). */
    @Column(name = "UOM", length = 30)
    private String uom;

    /** Tỉnh nhận hàng — {@code SYNC_AREA.CODE} cấp TINH (mã chính thức 2 số, tham chiếu mềm); trống với xuất bán/điều chuyển. */
    @Column(name = "PROVINCE_CODE", length = 50)
    private String provinceCode;

    /** Xã nhận hàng — {@code SYNC_AREA.CODE} cấp XA (mã chính thức 5 số, tham chiếu mềm); chỉ quyết định cấp Chi Cục có. */
    @Column(name = "COMMUNE_CODE", length = 50)
    private String communeCode;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}