package com.fis.inventory.service.impl;

import com.fis.inventory.dto.StockLotGoodsDto;
import com.fis.inventory.repository.StockLotGoodsRepository;
import com.fis.inventory.service.StockLotLookupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Phiếu kiểm tra chất lượng (phieu-kiem-tra-chat-luong.md): khi Loại kiểm tra ≠ Trước khi nhập kho và đã chọn Lô thì Tên hàng
 * tự điền theo HÀNG THỰC trong Lô (nguồn tồn kho) và Khối lượng kiểm tra = tồn của hàng đó.
 *
 * <p>Lô có nhiều mặt hàng (hoặc chọn nhiều lô) ⇒ lấy mặt hàng có tồn lớn nhất, cộng tồn của nó qua các lô. Lô không có hàng
 * ⇒ trả rỗng để FE giữ nguyên các ô (md: "không tra được hàng trong lô thì để trống").</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockLotLookupServiceImpl implements StockLotLookupService {

    /** Loại kiểm tra "Trước khi nhập kho" — hàng chưa vào kho nên không tra theo Lô. */
    private static final String BEFORE_IMPORT = "0";
    private static final int MAX_LOTS = 50;

    private final StockLotGoodsRepository repository;

    @Override
    @Transactional(readOnly = true)
    public StockLotGoodsDto lotGoods(String lotIds, String inspectionKind) {
        String kind = inspectionKind == null ? "" : inspectionKind.trim();
        if (kind.isEmpty() || BEFORE_IMPORT.equals(kind)) {
            return StockLotGoodsDto.builder().build();
        }
        Set<Long> lots = parseLotIds(lotIds);
        if (lots.isEmpty()) {
            return StockLotGoodsDto.builder().build();
        }
        List<Object[]> rows = repository.goodsInLots(lots);
        if (rows.isEmpty()) {
            log.info("Lô {} không có hàng tồn — để FE giữ nguyên Tên hàng", lots);
            return StockLotGoodsDto.builder().build();
        }
        Object[] top = rows.get(0);
        return StockLotGoodsDto.builder()
                .goodsId(top[0] == null ? null : ((Number) top[0]).longValue())
                .goodsName(top[1] == null ? null : String.valueOf(top[1]))
                .qty(top[2] == null ? null : plain(new BigDecimal(String.valueOf(top[2]))))
                .build();
    }

    /** Bỏ số 0 thừa nhưng không để dạng khoa học (500.000 → 500, không phải 5E+2 khi ra JSON). */
    private static BigDecimal plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    private static Set<Long> parseLotIds(String raw) {
        Set<Long> ids = new LinkedHashSet<>();
        if (raw == null) {
            return ids;
        }
        // Điểm kết nối URL-encode giá trị khi nội suy vào PATH; nếu bị encode lần nữa thì dấu phẩy tới đây là "%2C"
        for (String part : raw.replace("%2C", ",").replace("%2c", ",").split(",")) {
            try {
                ids.add(Long.parseLong(part.trim()));
            } catch (NumberFormatException ignored) {
                // giá trị không phải số ⇒ bỏ qua
            }
            if (ids.size() >= MAX_LOTS) {
                break;
            }
        }
        return ids;
    }
}
