package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mã + tên — dùng cho danh sách con (vd Bộ/ngành quản lý của 1 loại hàng).
 *
 * <p>Tên trường JSON tiếng Việt không dấu, camelCase (hanx chốt 22/10) — tên biến Java giữ tiếng Anh theo quy ước code.</p>
 *
 * @since 22/10/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Cặp mã - tên")
public class PartnerCodeNameDto {

    @Schema(description = "Mã", example = "BTC")
    @JsonProperty("ma")
    private String code;

    @Schema(description = "Tên", example = "Bộ Tài chính")
    @JsonProperty("ten")
    private String name;
}
