package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Trọn bộ nguồn combobox của màn "Quản lý chứng thư" — FE nạp MỘT lần khi vào màn (danh mục cỡ vài chục đến vài trăm
 * dòng), dùng cho cả form Thêm/Sửa lẫn Lọc nâng cao.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class DocRegisterOptionsDto {

    /** Loại chứng từ — Danh mục chứng từ (DOC_TYPE) Hiệu lực. */
    private List<DocRegisterOptionDto> docTypes;
    /** Số hợp đồng (kèm ngày ký) — phân hệ hợp đồng. */
    private List<DocRegisterOptionDto> contracts;
    /** Điểm kho thuộc chi cục của người đăng nhập, nhãn "Mã - Tên". */
    private List<DocRegisterOptionDto> warehouses;
    /** Nhà cung cấp (bên bán hàng). */
    private List<DocRegisterOptionDto> suppliers;
    /** Tổ chức giám định / thử nghiệm — Danh mục dùng chung loại INSPECTIONORG (Hiệu lực). */
    private List<DocRegisterOptionDto> inspectionOrgs;
    /** Loại hàng — Danh mục loại hàng hóa. */
    private List<DocRegisterOptionDto> goodsCategories;
    /** Tên hàng hóa — Danh mục hàng DTQG; {@code parentId} = Loại hàng. */
    private List<DocRegisterOptionDto> goods;
    /** Gói thầu đang có trong dữ liệu chứng thư (distinct). */
    private List<String> bidPackages;

    /** Chi cục của tài khoản đăng nhập (ô Chi cục khóa trên form); null khi không xác định được. */
    private Long currentOrgUnitId;
    private String currentOrgUnitName;
}
