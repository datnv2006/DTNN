package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API 4 — 1 nút trong cây Danh mục kho (Cục / Chi cục / Điểm kho / Nhà kho / Ngăn / Lô).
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
@Schema(description = "Nút kho")
public class PartnerWarehouseDto {

    @Schema(description = "Mã kho", example = "DK-HN-02")
    @JsonProperty("maKho")
    private String warehouseCode;

    @Schema(description = "Tên kho", example = "Điểm kho Đông Anh")
    @JsonProperty("tenKho")
    private String warehouseName;

    @Schema(description = "Đơn vị cấp trên — mã; null = nút gốc", example = "CC-HN")
    @JsonProperty("maDonViCapTren")
    private String parentCode;

    @Schema(description = "Đơn vị cấp trên — tên", example = "Chi cục Dự trữ Hà Nội")
    @JsonProperty("tenDonViCapTren")
    private String parentName;
}
