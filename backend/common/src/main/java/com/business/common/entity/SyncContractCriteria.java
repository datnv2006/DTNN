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

import java.time.LocalDateTime;

/**
 * ĐỒNG BỘ chỉ tiêu chất lượng / yêu cầu chất lượng ghi trên hợp đồng
 *
 * @author system
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_CONTRACT_CRITERIA")
@AllArgsConstructor
@NoArgsConstructor
public class SyncContractCriteria {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_CONTRACT_CRITERIA")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_CONTRACT_CRITERIA", name = "SEQ_SYNC_CONTRACT_CRITERIA", allocationSize = 1)
    @Column(name = "CONTRACT_CRITERIA_ID")
    private Long contractCriteriaId;

    /** Hợp đồng {@code -> SYNC_CONTRACT.CONTRACT_ID} — bắt buộc. */
    @Column(name = "CONTRACT_ID", nullable = false)
    private Long contractId;

    /**
     * Dòng hàng áp dụng {@code -> SYNC_CONTRACT_GOODS.CONTRACT_GOODS_ID}.
     */
    @Column(name = "CONTRACT_GOODS_ID")
    private Long contractGoodsId;

    /** Thứ tự chỉ tiêu. */
    @Column(name = "SEQ_NO", precision = 4)
    private Integer seqNo;

    /** Tên chỉ tiêu chất lượng — bắt buộc. */
    @Column(name = "CRITERIA_NAME", length = 255, nullable = false)
    private String criteriaName;

    /**
     * Yêu cầu chất lượng — giữ nguyên chuỗi bên nguồn trả (vd {@code "<= 14%"}).
     */
    @Column(name = "REQUIREMENT", length = 1000)
    private String requirement;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}