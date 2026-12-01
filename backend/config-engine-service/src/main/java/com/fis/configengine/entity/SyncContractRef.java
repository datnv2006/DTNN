package com.fis.configengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

/**
 * Hợp đồng đồng bộ (bảng SYNC_CONTRACT) — chỉ ĐỌC, chỉ khai cột dùng để lọc danh sách chứng từ theo nhóm hàng
 * ({@code DocHeaderSpecification.hasGoodsGroup}). Entity đầy đủ ở module {@code common}, không nằm trong
 * {@code @EntityScan} của service này.
 */
@Getter
@Entity
@Immutable
@Table(name = "SYNC_CONTRACT")
public class SyncContractRef {

    @Id
    @Column(name = "CONTRACT_ID")
    private Long contractId;

    @Column(name = "CONTRACT_NO", length = 50)
    private String contractNo;

    /** 1 = còn hiệu lực. */
    @Column(name = "STATUS")
    private Integer status;
}
