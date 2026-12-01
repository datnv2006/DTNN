package com.fis.configengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

/** Dòng hàng của hợp đồng đồng bộ (bảng SYNC_CONTRACT_GOODS) — chỉ ĐỌC, xem {@link SyncContractRef}. */
@Getter
@Entity
@Immutable
@Table(name = "SYNC_CONTRACT_GOODS")
public class SyncContractGoodsRef {

    @Id
    @Column(name = "CONTRACT_GOODS_ID")
    private Long contractGoodsId;

    @Column(name = "CONTRACT_ID")
    private Long contractId;

    /** Loại hàng hóa → GOODS_CATEGORY.GOODS_CATEGORY_ID. */
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;
}
