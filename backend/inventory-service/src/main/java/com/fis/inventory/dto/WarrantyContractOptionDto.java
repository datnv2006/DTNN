package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Một dòng hàng của hợp đồng cho ô "Số hợp đồng" màn Bảo hành vật tư thiết bị.
 *
 * <p>Đặc tả {@code bao-hanh-vt-tb.md} Khung 1: chọn Số hợp đồng → tự điền Loại VTTB + Tên hàng
 * ({@code Tên hàng - năm sản xuất - xuất xứ}); Loại bảo hành "Theo HĐ" → tự điền Đơn vị + Địa chỉ
 * bảo hành theo Bên B. Một hợp đồng có nhiều dòng hàng nên trả PHẲNG mỗi dòng hàng một bản ghi,
 * FE gom theo {@link #contractNo}.</p>
 *
 * <p>Nguồn: {@code SYNC_CONTRACT} + {@code SYNC_CONTRACT_GOODS} + {@code SYNC_SUPPLIER} (bảng đồng
 * bộ từ hệ thống ngoài, thêm 2026-09-30). Đo 2026-09-30: cả 3 bảng 0 dòng trên DEV.</p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WarrantyContractOptionDto {

    private String contractNo;
    private LocalDate contractSignDate;
    private String contractName;
    /** Bên B của hợp đồng — ưu tiên tên trong danh mục nhà cung cấp. */
    private String supplierName;
    private String supplierAddress;

    private Long goodsCategoryId;
    private Long goodsId;
    private String goodsName;
    private Integer manufactureYear;
    private String origin;
    /** Mùa vụ (tên) — Sổ bảo quản tự điền khi loại hàng là Lương thực. */
    private String cropSeason;
}
