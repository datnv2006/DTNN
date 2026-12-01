package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Cây Loại hàng / Tên hàng (cột trái màn "Import báo cáo chất lượng theo tháng"): loại hàng có Bộ/ngành quản lý chứa mã
 * BTC, con là CHỈ tên hàng đã có mẫu import (md dòng 13).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class QualityMonthlyTreeDto {

    private List<CategoryNode> categories;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CategoryNode {
        private Long id;
        private String code;
        private String name;
        private List<GoodsNode> goods;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GoodsNode {
        private Long id;
        private String code;
        private String name;
        /** Mẫu import của tên hàng (GAO / THOC / MUOI). */
        private String templateCode;
    }
}
