package com.fis.configengine.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Bộ lọc danh sách văn bản. Mọi trường tuỳ chọn; trống = không lọc. Ngày dạng {@code yyyy-MM-dd}.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocumentManagementFilterRequest {

    /** Tìm nhanh theo Số văn bản hoặc Trích yếu. */
    private String keyword;
    /** {@code nhap} | {@code xuat}; trống = cả hai chiều. */
    private String nhapXuat;
    /** Mã loại hàng ({@code GOODS_CATEGORY.CATEGORY_CODE}). */
    private String loaiHang;
    /** Mã hình thức ({@code DOC_HEADER.METHOD}). */
    private String hinhThuc;
    /** Mã Phân loại (QD · CV · TTR…); {@code QD} gồm cả bản ghi lập trước khi có Phân loại. */
    private String phanLoai;
    private String documentNo;
    /** Ngày ban hành từ / đến (gồm cả hai đầu). */
    private String ngayTu;
    private String ngayDen;
    private String donViBanHanh;
    /** DuThao | ChoDuyet | DaDuyet | TuChoi | DaHuy. */
    private String trangThai;
}
