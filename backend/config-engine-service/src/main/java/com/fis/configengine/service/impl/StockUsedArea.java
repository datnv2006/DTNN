package com.fis.configengine.service.impl;

import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.repository.StockPostingRepository.MovementDetail;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Tích lượng kho sử dụng (m²) của phiếu nhập vật tư — ô {@value #FIELD_KEY} (phieu-nhap-kho.md mục 12b): <i>"Khi phiếu
 * chuyển Đã duyệt, giá trị được cập nhật vào tồn kho (giống số lượng hàng hóa)"</i>.
 *
 * <p>Phiếu ghi MỘT số cho cả phiếu, còn tồn giữ theo dòng chi tiết (lô / serial) ⇒ chia theo số lượng cho các dòng phiếu
 * sinh ra, làm tròn 2 số lẻ ({@code NUMBER(18,2)}), phần lẻ dồn vào dòng cuối để tổng các dòng đúng bằng số trên phiếu.
 * Dòng con biến động ({@code STOCK_MOVEMENT_DETAIL.USED_AREA}) giữ đúng phần đã cộng để hủy phiếu trừ lại chính xác.</p>
 */
final class StockUsedArea {

    static final String FIELD_KEY = "WH_USED_AREA";
    private static final int SCALE = 2;

    private StockUsedArea() {
    }

    /** Tích lượng ghi trên phiếu; trống / không phải số / không dương ⇒ {@code null} (không ghi). */
    static BigDecimal ofVoucher(StockPostingRepository repository, Long docHeaderId) {
        return repository.headerAttr(docHeaderId, List.of(FIELD_KEY))
                .map(StockDocLines::toDecimal)
                .filter(v -> v.signum() > 0)
                .map(v -> v.setScale(SCALE, RoundingMode.HALF_UP))
                .orElse(null);
    }

    /**
     * Chia {@code total} theo tỉ lệ {@code weights}; {@code total} NULL ⇒ toàn NULL. Tổng kết quả = {@code total} (phần
     * lẻ do làm tròn vào phần tử cuối có trọng số dương).
     */
    static List<BigDecimal> split(BigDecimal total, List<BigDecimal> weights) {
        List<BigDecimal> parts = new ArrayList<>();
        BigDecimal sum = weights.stream().filter(Objects::nonNull).filter(w -> w.signum() > 0)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        if (total == null || sum.signum() <= 0) {
            weights.forEach(w -> parts.add(null));
            return parts;
        }
        int last = -1;
        for (int i = 0; i < weights.size(); i++) {
            if (weights.get(i) != null && weights.get(i).signum() > 0) {
                last = i;
            }
        }
        BigDecimal given = BigDecimal.ZERO;
        for (int i = 0; i < weights.size(); i++) {
            BigDecimal w = weights.get(i);
            if (w == null || w.signum() <= 0) {
                parts.add(null);
            } else if (i == last) {
                parts.add(total.subtract(given).setScale(SCALE, RoundingMode.HALF_UP));
            } else {
                BigDecimal part = total.multiply(w).divide(sum, SCALE, RoundingMode.HALF_UP);
                given = given.add(part);
                parts.add(part);
            }
        }
        return parts;
    }

    /** Tổng tích lượng của các dòng con (bỏ NULL); không dòng nào có ⇒ {@code null}. */
    static BigDecimal sum(List<MovementDetail> details) {
        return details.stream().map(MovementDetail::usedArea).filter(Objects::nonNull)
                .reduce(BigDecimal::add).orElse(null);
    }

    static BigDecimal negate(BigDecimal value) {
        return value == null ? null : value.negate();
    }
}
