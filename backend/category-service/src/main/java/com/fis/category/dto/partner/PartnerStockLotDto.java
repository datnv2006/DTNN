package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * API 1 — tồn của 1 lần nhập (mẻ hàng của 1 phiếu nhập kho / 1 lần nhập hoặc tồn đầu của Bộ/Ngành / 1 số dư khởi tạo)
 * tại ngày tra cứu. Gồm cả kho của Cục lẫn kho của các Bộ/Ngành (D8 23/10).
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
@Schema(description = "Tồn kho theo lần nhập tại ngày tra cứu")
public class PartnerStockLotDto {

    @Schema(description = "Kho — mã ngăn/lô kho đang chứa hàng", example = "LOT-DT-042")
    @JsonProperty("maKho")
    private String warehouseCode;

    @Schema(description = "Kho — tên ngăn/lô kho đang chứa hàng", example = "Lô 04-2")
    @JsonProperty("tenKho")
    private String warehouseName;

    @Schema(description = "Mã hàng", example = "6968")
    @JsonProperty("maHang")
    private String goodsCode;

    @Schema(description = "Số lượng tồn tại ngày tra cứu = nhập − xuất đã duyệt có ngày nhập/xuất ≤ ngày tra cứu", example = "25")
    @JsonProperty("soLuong")
    private BigDecimal quantity;

    @Schema(description = "Đơn giá nhập (VNĐ); null nếu phiếu nhập không ghi đơn giá", example = "12200")
    @JsonProperty("donGia")
    private BigDecimal unitPrice;

    @Schema(description = "Giá trị = Số lượng × Đơn giá (VNĐ); null khi chưa có đơn giá", example = "305000")
    @JsonProperty("giaTri")
    private BigDecimal amount;

    @Schema(description = "Năm thực hiện = Năm kế hoạch ghi trên phiếu nhập kho", example = "2026")
    @JsonProperty("namThucHien")
    private Integer planYear;

    @Schema(description = "Đợt nhập ghi trên Quyết định nhập hàng (cấp Cục, Đợt 1 → Đợt 5) mà phiếu nhập kho thực hiện — lần ngược theo chuỗi văn bản căn cứ. Null với số dư khởi tạo hoặc khi quyết định không ghi đợt", example = "1")
    @JsonProperty("dot")
    private Integer batchNo;

    @Schema(description = "Hợp đồng — số hợp đồng ghi trên phiếu nhập kho", example = "HD-01/2026/CDTNN")
    @JsonProperty("soHopDong")
    private String contractNo;

    @Schema(description = "Năm sản xuất — theo dòng hàng của hợp đồng (Quản lý hợp đồng) khớp Số hợp đồng + mặt hàng", example = "2026")
    @JsonProperty("namSanXuat")
    private String manufactureYear;

    @Schema(description = "Hạn lưu kho còn lại (số ngày) = Hạn lưu kho − Ngày tra cứu; âm = đã quá hạn. Hạn lưu kho = hạn ghi trên lô, chưa ghi thì Ngày nhập + Thời gian lưu kho (tháng) của mặt hàng; null nếu không tính được", example = "731")
    @JsonProperty("soNgayLuuKhoConLai")
    private Long remainingStorageDays;
}
