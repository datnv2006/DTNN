package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * API 3 — 1 loại hàng trong Danh mục loại hàng hóa kèm Bộ/ngành quản lý.
 *
 * <p>Tên trường JSON tiếng Việt không dấu, camelCase (hanx chốt 22/10) — tên biến Java giữ tiếng Anh theo quy ước code.</p>
 *
 * @since 22/10/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Loại hàng dự trữ quốc gia")
public class PartnerGoodsCategoryDto {

    @Schema(description = "Mã loại hàng", example = "LT")
    @JsonProperty("maLoaiHang")
    private String categoryCode;

    @Schema(description = "Tên loại hàng", example = "Lương thực")
    @JsonProperty("tenLoaiHang")
    private String categoryName;

    @Schema(description = "Bộ/ngành quản lý loại hàng (nhiều giá trị). Mã theo AP_DOMAIN TYPE=MINISTRY")
    @JsonProperty("boNganh")
    private List<PartnerCodeNameDto> ministries;
}
