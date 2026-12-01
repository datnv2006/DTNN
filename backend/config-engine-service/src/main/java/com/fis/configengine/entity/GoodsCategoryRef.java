package com.fis.configengine.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import org.hibernate.annotations.Immutable;

/** Loại hàng hóa (bảng GOODS_CATEGORY) — chỉ ĐỌC, xem {@link SyncContractRef}. */
@Getter
@Entity
@Immutable
@Table(name = "GOODS_CATEGORY")
public class GoodsCategoryRef {

    @Id
    @Column(name = "GOODS_CATEGORY_ID")
    private Long goodsCategoryId;

    /** Mã loại hàng — màn Kiểm tra chất lượng dùng LT (Lương thực) / MUOI (Muối) làm nhóm. */
    @Column(name = "CATEGORY_CODE", length = 50)
    private String categoryCode;
}
