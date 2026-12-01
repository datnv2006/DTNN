package com.fis.inventory.model.request;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * Bộ lọc tìm kiếm màn "Quản lý chứng thư".
 *
 * <p>Mọi điều kiện ghép bằng AND: ô tìm nhanh + 8 điều kiện Lọc nâng cao + nút cây Loại hàng / Tên hàng
 * (md 6-Quan-ly-chung-thu.md dòng 37).</p>
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DocRegisterFilterRequest {

    /** Ô "Tìm nhanh": gần đúng, KHÔNG phân biệt dấu/hoa thường, theo Loại chứng từ + Số chứng thư / Số phiếu. */
    private String keyword;

    /** Lọc nâng cao — Điểm kho. */
    private Long warehouseId;
    /** Lọc nâng cao — Nhà cung cấp. */
    private Long supplierId;
    /** Lọc nâng cao — Tổ chức giám định (TÊN đúng như lúc chọn). */
    private String inspectionOrg;
    /** Lọc nâng cao — Loại hàng. */
    private Long goodsCategoryId;
    /** Lọc nâng cao — Tên hàng hóa (toàn bộ tên hàng, không cascade theo Loại hàng). */
    private Long goodsId;
    /** Lọc nâng cao — Số hợp đồng. */
    private String contractNo;
    /** Lọc nâng cao — Gói thầu. */
    private String bidPackage;
    /** Lọc nâng cao — Ngày cấp từ ngày (có điều kiện ngày thì bản ghi không có Ngày cấp bị loại). */
    private LocalDate docDateFrom;
    /** Lọc nâng cao — Ngày cấp đến ngày. */
    private LocalDate docDateTo;

    /** Nút cây — Loại hàng (kết hợp AND với bộ lọc nâng cao). */
    private Long treeGoodsCategoryId;
    /** Nút cây — Tên hàng (kết hợp AND với bộ lọc nâng cao). */
    private Long treeGoodsId;
}
