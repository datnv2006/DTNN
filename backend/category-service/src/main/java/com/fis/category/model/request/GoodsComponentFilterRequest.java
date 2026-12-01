package com.fis.category.model.request;

import lombok.Data;

import java.time.LocalDate;

@Data
public class GoodsComponentFilterRequest {

    /** ACCESSORY / PART — bắt buộc (mỗi tab 1 danh sách riêng). */
    private String componentType;
    /** Nút hàng hóa trên cây: lấy cả nút con. */
    private Long goodsId;
    /** Nút loại hàng trên cây (khi chưa chọn goodsId). */
    private Long goodsCategoryId;
    /** Tìm nhanh theo Mã hoặc Tên. */
    private String keyword;
    private Integer status;
    private LocalDate updatedFrom;
    private LocalDate updatedTo;
}
