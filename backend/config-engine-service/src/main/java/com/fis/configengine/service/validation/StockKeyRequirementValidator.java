package com.fis.configengine.service.validation;

import com.fis.configengine.dto.DocTypeConfigDto;
import com.fis.configengine.dto.DocTypeGridConfigDto;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Chứng từ có TÁC ĐỘNG KHO phải khai đủ khoá hệ thống trong MỘT lưới (cau-hinh-chung-tu.md §4.2, §5).
 *
 * <p>{@code V_DOC_LINE} đọc đúng các khoá này để ghi {@code STOCK_MOVEMENT}; thiếu một khoá thì phiếu duyệt
 * xong mà tồn kho không đổi, không báo lỗi. Màn Cấu hình chứng từ chỉ nhắc, nên chốt chặn thật nằm ở đây — chạy
 * lúc gửi duyệt, trước khi chuỗi ký bắt đầu, để không để lại phiếu ký dở rồi mới bị chặn ở bước cuối.
 *
 * @author system
 * @since 2026-10-05
 */
@Component
@RequiredArgsConstructor
public class StockKeyRequirementValidator {

    /** Khoá hệ thống mà lưới của chứng từ có tác động kho bắt buộc phải có. */
    public static final List<String> SYSTEM_KEYS = List.of("GOODS_ID", "WAREHOUSE_ID", "ACTUAL_QTY", "UOM");

    private static final String NO_STOCK_EFFECT = "NONE";

    private final MessageHelper messageHelper;

    public void validate(DocTypeConfigDto config) {
        if (config == null || !hasStockEffect(config.getStockEffect())) {
            return;
        }
        List<DocTypeGridConfigDto> grids = config.getGrids() == null ? List.of() : config.getGrids();
        boolean complete = grids.stream().anyMatch(grid -> columnsOf(grid).containsAll(SYSTEM_KEYS));
        if (!complete) {
            throw new ValidationException(messageHelper.getMessage(
                    "docType.stock.systemKeysMissing", config.displayName(), String.join(" · ", SYSTEM_KEYS)));
        }
    }

    private static boolean hasStockEffect(String stockEffect) {
        return stockEffect != null && !stockEffect.isBlank() && !NO_STOCK_EFFECT.equalsIgnoreCase(stockEffect.trim());
    }

    private static Set<String> columnsOf(DocTypeGridConfigDto grid) {
        if (grid == null || grid.getCols() == null) {
            return Set.of();
        }
        return grid.getCols().stream()
                .filter(col -> col != null && !col.isBlank())
                .map(col -> col.trim().toUpperCase(Locale.ROOT))
                .collect(Collectors.toSet());
    }
}
