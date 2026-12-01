package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API 2 — 1 mặt hàng trong Danh mục hàng DTQG (chỉ bản ghi còn hiệu lực).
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
@Schema(description = "Mặt hàng dự trữ quốc gia")
public class PartnerGoodsDto {

    @Schema(description = "Mã hàng", example = "0101")
    @JsonProperty("maHang")
    private String goodsCode;

    @Schema(description = "Tên hàng", example = "Gạo tẻ")
    @JsonProperty("tenHang")
    private String goodsName;

    @Schema(description = "Đơn vị tính — mã (AP_DOMAIN TYPE=UNIT, khớp trường code của API I.5)", example = "11")
    @JsonProperty("maDonViTinh")
    private String uomCode;

    @Schema(description = "Đơn vị tính — tên; chưa khai trong danh mục ĐVT thì bằng mã", example = "Tấn")
    @JsonProperty("tenDonViTinh")
    private String uomName;

    @Schema(description = "Loại hàng — mã (khớp API I.3)", example = "LT")
    @JsonProperty("maLoaiHang")
    private String categoryCode;

    @Schema(description = "Loại hàng — tên", example = "Lương thực")
    @JsonProperty("tenLoaiHang")
    private String categoryName;
}
