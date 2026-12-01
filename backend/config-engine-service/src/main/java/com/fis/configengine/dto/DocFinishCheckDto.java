package com.fis.configengine.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Đối chiếu chỉ tiêu trước khi Kết thúc nhập hàng của nhánh Chi cục (qd-nhap-hang.md § Kết thúc nhập hàng). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocFinishCheckDto {

    /** Mặt hàng nhập thiếu so với chỉ tiêu; rỗng = nhập đủ hoặc nhánh không có chỉ tiêu. */
    @Builder.Default
    private List<Line> shortfalls = new ArrayList<>();

    /** Lý do không nhập đủ đã ghi trên QĐ đầu nhánh (nhánh đã kết thúc trước đó). */
    private String reason;

    /**
     * Chiều nhập: câu BE sẽ trả nếu Kết thúc ngay bây giờ (còn Dự thảo / Chờ duyệt, NHVK Đang nhập, thiếu BC kiểm kê… — luật
     * bật theo AP_DOMAIN {@code IMPORT_BRANCH_RULE}); null = Kết thúc được. FE hiện trong popup, không cho Xác nhận.
     */
    private String blockedReason;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Line {
        private Long goodsId;
        private String goodsName;
        private String uom;
        /** Chỉ tiêu được giao cho Chi cục. */
        private BigDecimal quota;
        /** Tổng thực nhập trên Phiếu nhập kho Đã duyệt của nhánh. */
        private BigDecimal imported;
        private BigDecimal missing;
    }
}
