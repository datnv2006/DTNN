package com.fis.inventory.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Hàng thực trong Lô — nguồn "Lấy dữ liệu ngoài" của Phiếu kiểm tra chất lượng (khi kiểm tra trong kho): FE gọi qua
 * điểm kết nối {@code API_LOT_GOODS_LOOKUP}, các {@code JSON_PATH} ({@code $.data.goodsName}, {@code $.data.qty}) điền
 * Tên hàng và Khối lượng kiểm tra. Lô không có hàng / loại kiểm tra không áp dụng ⇒ object rỗng (FE giữ nguyên ô).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class StockLotGoodsDto {

    /** Mặt hàng có số lượng lớn nhất trong các lô đã chọn. */
    private Long goodsId;
    private String goodsName;
    /** Tồn của mặt hàng đó, cộng qua các lô đã chọn. */
    private BigDecimal qty;
}
