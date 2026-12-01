package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Nút cây "Đơn vị/vị trí lưu kho" của popup Cập nhật: Chi cục › Điểm kho › Nhà kho › Ngăn › Lô. Cây chỉ gồm nhánh dẫn
 * tới Ngăn/lô ĐANG CHỨA hàng của mẫu (theo tồn kho) và vị trí đang lưu của bản ghi.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyLocationNodeDto {

    private Long id;
    private String code;
    private String name;
    /** BRANCH | SITE | BUILDING | COMPARTMENT | LOT. */
    private String whLevel;
    /**
     * Chọn được để lưu: Lô, hoặc Ngăn KHÔNG chia lô. Nút cấp cao hơn vẫn bấm chọn được nhưng popup báo "Chọn tiếp tới Lô
     * (hoặc Ngăn không chia lô)." (md dòng 54).
     */
    private boolean leaf;
    private List<QualityMonthlyLocationNodeDto> children;
}
