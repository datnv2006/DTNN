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
 * ĐỒNG BỘ điểm kho của hợp đồng (bảng {@code SYNC_CONTRACT_SITE}) — sheet Tích hợp PB8 dòng 15.
 *
 * <p>Một hợp đồng có nhiều điểm kho. Ô <i>Số hợp đồng</i> của chứng từ nhập chỉ liệt kê hợp đồng có điểm kho
 * thuộc Chi cục của nhánh (nhap-hang/0-thiet-ke-tong-quan.md §4.4.1).</p>
 */
@Getter
@Setter
@Entity
@Builder
@Table(name = "SYNC_CONTRACT_SITE")
@AllArgsConstructor
@NoArgsConstructor
public class SyncContractSite {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "SEQ_SYNC_CONTRACT_SITE")
    @SequenceGenerator(sequenceName = "SEQ_SYNC_CONTRACT_SITE", name = "SEQ_SYNC_CONTRACT_SITE", allocationSize = 1)
    @Column(name = "CONTRACT_SITE_ID")
    private Long contractSiteId;

    /** Hợp đồng {@code -> SYNC_CONTRACT.CONTRACT_ID} — bắt buộc. */
    @Column(name = "CONTRACT_ID", nullable = false)
    private Long contractId;

    /** Thứ tự điểm kho trên hợp đồng. */
    @Column(name = "SEQ_NO", precision = 4)
    private Integer seqNo;

    /** Điểm kho {@code -> WAREHOUSE} (WH_LEVEL='SITE'); null = chưa khớp được mã nguồn. */
    @Column(name = "WAREHOUSE_ID")
    private Long warehouseId;

    /** Mã điểm kho đúng như nguồn trả — khoá khớp sang {@code WAREHOUSE.CODE}. */
    @Column(name = "SITE_CODE", length = 50)
    private String siteCode;

    /** Tên điểm kho đúng như nguồn trả. */
    @Column(name = "SITE_NAME", length = 255)
    private String siteName;

    @Column(name = "CREATED_BY", length = 100)
    private String createdBy;

    @Column(name = "CREATED_AT")
    private LocalDateTime createdAt;

    @Column(name = "UPDATED_BY", length = 100)
    private String updatedBy;

    @Column(name = "UPDATED_AT")
    private LocalDateTime updatedAt;
}
