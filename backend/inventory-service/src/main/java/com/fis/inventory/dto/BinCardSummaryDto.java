package com.fis.inventory.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Kết quả một lượt <b>Tổng hợp thẻ</b> (the-kho.md §Mục đích): số phiếu đã sinh thẻ Dự thảo, và phiếu bị bỏ qua kèm
 * lý do (không quy về đúng một Ngăn/Lô, dòng thiếu đơn giá/số lượng…). Hai danh sách rỗng = không có phiếu nào cần
 * tổng hợp.
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
@Builder
public class BinCardSummaryDto {

    /** Số phiếu đã được sinh thẻ, theo thứ tự quét. */
    private List<String> createdVoucherNos;
    private List<SkippedVoucher> skipped;

    /** Phiếu không sinh được thẻ. */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class SkippedVoucher {
        private String voucherNo;
        private String reason;
    }
}
