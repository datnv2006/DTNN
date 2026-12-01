package com.fis.configengine.model.response;

import com.fis.configengine.model.request.OpeningBalanceLine;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/** Trạng thái màn Số dư khởi tạo. */
@Data
@Builder
public class OpeningBalanceDto {

    /** Ngày khởi tạo hệ thống {@code yyyy-MM-dd}; NULL = chưa đặt. */
    private String openingDate;
    private boolean locked;
    private String lockedBy;
    private LocalDateTime lockedAt;
    private List<OpeningBalanceLine> lines;

    /** Nút kho cho cascade Điểm kho → Nhà kho → Ngăn → Lô. */
    public record Location(Long id, Long parentId, String code, String name, String level, BigDecimal usableArea) {
    }

    /** Mặt hàng DTQG; {@code requireArea} = phải nhập Tích lượng kho sử dụng (m²). */
    public record Goods(Long id, String code, String name, String uom, String uomName, boolean requireArea) {
    }

    /** Danh mục cho màn: vị trí kho + mặt hàng. */
    public record Options(List<Location> locations, List<Goods> goods) {
    }
}
