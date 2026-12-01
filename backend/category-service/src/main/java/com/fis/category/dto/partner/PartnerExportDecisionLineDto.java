package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * API 6 — 1 dòng hàng thực xuất của Phiếu xuất kho ĐÃ DUYỆT thuộc quyết định (BA chốt 22/10).
 *
 * <p>Chỉ gồm trường sheet "API cung cấp cho Liên danh" liệt kê (hanx chốt 22/10).</p>
 *
 * <p>Tên trường JSON tiếng Việt không dấu, camelCase (hanx chốt 22/10) — tên biến Java giữ tiếng Anh theo quy ước code.</p>
 *
 * @since 22/10/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Dòng hàng thực xuất theo phiếu xuất kho của quyết định")
public class PartnerExportDecisionLineDto {

    @Schema(description = "Kho — mã nhà kho xuất (Bên giao)", example = "NK-HN02-A")
    @JsonProperty("maKho")
    private String warehouseCode;

    @Schema(description = "Kho — tên nhà kho xuất", example = "Nhà kho B1")
    @JsonProperty("tenKho")
    private String warehouseName;

    @Schema(description = "Mã hàng", example = "6968")
    @JsonProperty("maHang")
    private String goodsCode;

    @Schema(description = "Số lượng thực xuất trên phiếu xuất kho (trống thì lấy số lượng theo chứng từ)", example = "5")
    @JsonProperty("soLuong")
    private BigDecimal quantity;

    @Schema(description = "Đơn giá trên phiếu xuất kho (VNĐ)", example = "185000000")
    @JsonProperty("donGia")
    private BigDecimal unitPrice;

    @Schema(description = "Đơn vị tính (tên; chưa khai trong danh mục ĐVT thì là mã)", example = "Cái")
    @JsonProperty("donViTinh")
    private String uom;

    @Schema(description = "Giá trị = Thành tiền trên phiếu; phiếu không ghi thì Số lượng × Đơn giá (VNĐ)", example = "925000000")
    @JsonProperty("giaTri")
    private BigDecimal amount;

    @Schema(description = "Ngày kết thúc = Thời gian thực hiện đến ngày của quyết định (yyyy-MM-dd); null nếu không tìm thấy Quyết định xuất hàng đã duyệt cùng số", example = "2026-11-30")
    @JsonProperty("ngayKetThuc")
    private LocalDate endDate;

    @Schema(description = "Đơn vị xuất — mã Chi cục", example = "CC-HN")
    @JsonProperty("maDonViXuat")
    private String exportUnitCode;

    @Schema(description = "Đơn vị xuất — tên Chi cục", example = "Chi cục Dự trữ Hà Nội")
    @JsonProperty("tenDonViXuat")
    private String exportUnitName;

    @Schema(description = "Đơn vị nhận hàng ghi trên phiếu xuất kho", example = "BCH PCTT và TKCN tỉnh Quảng Bình")
    @JsonProperty("donViNhan")
    private String receiverOrgName;
}
