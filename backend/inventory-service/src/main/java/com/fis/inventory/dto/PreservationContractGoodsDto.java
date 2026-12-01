package com.fis.inventory.dto;

import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Một DÒNG HÀNG của hợp đồng cho ô "Số hợp đồng" trang bìa sổ (BA 14/10, câu 16 — thay Số quyết định nhập). Hợp đồng
 * nhiều dòng hàng thì mỗi dòng một lựa chọn — chọn xong tự điền Loại hàng + Tên hàng + 4 ô tách (Tỷ lệ tấm, Mùa vụ,
 * Năm sản xuất, Xuất xứ). Nguồn: {@code SYNC_CONTRACT} + {@code SYNC_CONTRACT_GOODS} (+ {@code GOODS} khi dòng hàng
 * thiếu tên/loại hàng).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PreservationContractGoodsDto {

    private String contractNo;
    /** Ngày ký hợp đồng. */
    private LocalDate contractDate;
    /** Trích yếu = tên hợp đồng. */
    private String summary;
    private Long goodsCategoryId;
    /** Tên loại hàng theo Danh mục loại hàng — để ô Loại hàng vẫn hiện được khi loại đó không còn nằm trong danh sách chọn. */
    private String goodsCategoryName;
    private Long goodsId;
    /** Tên đầy đủ của dòng hàng trong hợp đồng ("Gạo hạt dài - tỷ lệ tấm 5% - …"); thiếu thì tên danh mục. */
    private String goodsName;
    private Integer manufactureYear;
    private String origin;
    /** Mùa vụ đã đổi từ mã AP_DOMAIN sang tên (không khai thì giữ mã). */
    private String cropSeason;
    /**
     * Mã đơn vị tính theo Danh mục mặt hàng ({@code GOODS.UOM}, mã {@code AP_DOMAIN TYPE='UNIT'}) — tự điền ô Đơn vị
     * tính của bìa sổ. Trống khi dòng hàng chưa gắn mặt hàng trong danh mục.
     */
    private String uom;
    /** Tên ĐVT (kg / Tấn…) để hiển thị; chưa khai trong danh mục thì bằng mã. */
    private String uomName;
}
