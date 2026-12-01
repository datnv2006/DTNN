package com.fis.category.dto.partner;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * API 5 — 1 đơn vị tính (AP_DOMAIN TYPE=UNIT). Đủ cột của bảng trừ trạng thái và 4 cột audit.
 *
 * <p>Tên trường JSON tiếng Việt không dấu, camelCase (hanx chốt 22/10) — tên biến Java giữ tiếng Anh theo quy ước code.</p>
 *
 * @since 22/10/2026
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "Đơn vị tính")
public class PartnerUomDto {

    @Schema(description = "ID bản ghi (AP_DOMAIN.ID)", example = "101")
    @JsonProperty("id")
    private Long id;

    @Schema(description = "Nhóm danh mục — luôn là UNIT", example = "UNIT")
    @JsonProperty("nhom")
    private String type;

    @Schema(description = "Mã đơn vị tính — giá trị trường uomCode ở các API khác", example = "11")
    @JsonProperty("ma")
    private String code;

    @Schema(description = "Tên đơn vị tính", example = "Tấn")
    @JsonProperty("ten")
    private String name;

    @Schema(description = "Giá trị dùng khi map dữ liệu", example = "11")
    @JsonProperty("giaTri")
    private String value;

    @Schema(description = "Mô tả")
    @JsonProperty("moTa")
    private String description;
}
