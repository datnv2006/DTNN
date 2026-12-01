package com.fis.configengine.service.impl;

import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.response.OpeningBalanceDto.Goods;
import com.fis.configengine.model.response.OpeningBalanceDto.Location;
import com.fis.configengine.repository.OpeningBalanceRepository.OpeningRow;
import com.fis.core.helper.MessageHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Kiểm tra khi lưu dòng số dư khởi tạo (so-du-khoi-tao.md § Kiểm tra khi lưu) — áp chung cho nhập tay và Nhập từ Excel:
 * vị trí là Ngăn/Lô có trong Danh mục kho (ngăn đã chia lô thì phải chọn Lô); mỗi (vị trí × mặt hàng × đơn giá) một dòng;
 * mỗi ngăn/lô một mặt hàng; Số lượng, Đơn giá ≥ 0; Tích lượng kho sử dụng (m²) bắt buộc với vật tư và không vượt Tích
 * lượng kho còn lại của vị trí đã chọn, tính như ô 12a Phiếu nhập kho (BA vòng 10 Q2).
 *
 * <p>Trả HẾT lỗi (mỗi lỗi một dòng) thay vì dừng ở lỗi đầu — người nhập file sửa một lượt.</p>
 */
@Component
@RequiredArgsConstructor
class OpeningBalanceValidator {

    static final int MAX_MESSAGES = 30;

    private final MessageHelper messageHelper;

    /** Kiểm và chuẩn hoá (bỏ tích lượng ở hàng không phải vật tư). Rỗng = hợp lệ. */
    List<String> validate(List<OpeningBalanceLine> lines, OpeningBalanceContext ctx) {
        List<String> errors = new ArrayList<>();
        Map<String, Integer> firstRowByKey = new HashMap<>();
        Map<Long, Long> goodsByNode = new HashMap<>();
        for (int i = 0; i < lines.size(); i++) {
            OpeningBalanceLine line = lines.get(i);
            int row = line.getRowNo() != null ? line.getRowNo() : i + 1;
            Location node = line.getWarehouseId() == null ? null : ctx.locations().get(line.getWarehouseId());
            Goods goods = line.getGoodsId() == null ? null : ctx.goods().get(line.getGoodsId());
            checkLocation(errors, row, node, ctx);
            if (goods == null) {
                errors.add(msg("openingBalance.validation.goods", row));
            }
            checkAmounts(errors, line, row, goods);
            if (node != null && goods != null) {
                checkUniqueness(errors, new LineKey(line, row, node, goods), ctx, firstRowByKey, goodsByNode);
            }
        }
        errors.addAll(checkArea(lines, ctx));
        return errors.size() > MAX_MESSAGES ? errors.subList(0, MAX_MESSAGES) : errors;
    }

    private void checkLocation(List<String> errors, int row, Location node, OpeningBalanceContext ctx) {
        if (node == null || !ctx.isStockLocation(node)) {
            errors.add(msg("openingBalance.validation.location", row));
        } else if (ctx.compartmentsWithLots().contains(node.id())) {
            errors.add(msg("openingBalance.validation.lotRequired", row, node.name()));
        }
    }

    private void checkAmounts(List<String> errors, OpeningBalanceLine line, int row, Goods goods) {
        if (line.getUnitPrice() == null || line.getUnitPrice().signum() < 0) {
            errors.add(msg("openingBalance.validation.unitPrice", row));
        }
        if (line.getQty() == null || line.getQty().signum() < 0) {
            errors.add(msg("openingBalance.validation.qty", row));
        }
        if (goods != null && !goods.requireArea()) {
            line.setUsedArea(null);
        } else if (goods != null && (line.getUsedArea() == null || line.getUsedArea().signum() < 0)) {
            errors.add(msg("openingBalance.validation.usedArea", row));
        }
    }

    /** Một dòng đã có đủ vị trí và hàng. */
    private record LineKey(OpeningBalanceLine line, int row, Location node, Goods goods) {
    }

    private void checkUniqueness(List<String> errors, LineKey l, OpeningBalanceContext ctx,
                                 Map<String, Integer> firstRowByKey, Map<Long, Long> goodsByNode) {
        Location node = l.node();
        Goods goods = l.goods();
        BigDecimal price = l.line().getUnitPrice();
        String key = node.id() + "|" + goods.id() + "|" + (price == null ? "" : price.stripTrailingZeros().toPlainString());
        Integer dup = firstRowByKey.putIfAbsent(key, l.row());
        if (dup != null) {
            errors.add(msg("openingBalance.validation.duplicate", l.row(), dup));
        }
        Long other = goodsByNode.putIfAbsent(node.id(), goods.id());
        boolean otherInLines = other != null && !other.equals(goods.id());
        boolean otherInStock = ctx.stockedGoods().getOrDefault(node.id(), List.of()).stream()
                .anyMatch(g -> !Objects.equals(g, goods.id()));
        if (otherInLines || otherInStock) {
            errors.add(msg("openingBalance.validation.oneGoods", l.row(), node.name()));
        }
    }

    /**
     * Chặn vượt m² "như ô 12a Phiếu nhập kho" (BA vòng 10 Q2): chỉ xét VỊ TRÍ ĐÃ CHỌN của dòng; phần đang dùng lấy từ đúng nguồn
     * 12a ({@link OpeningBalanceContext#remainingArea} — gồm ngăn/lô con, giải phóng theo tỷ lệ xuất). Nguồn đếm cả dòng số dư
     * đang lưu, mà lưu / nhập Excel thì THAY các dòng chưa phát sinh biến động ⇒ cộng trả phần của chúng rồi mới cộng m² mới.
     * Dòng đã phát sinh biến động giữ nguyên (nguồn đã tính theo tỷ lệ còn lại) nên không cộng lại. Vị trí chưa khai m² ⇒
     * nguồn rỗng ⇒ không chặn.
     */
    private List<String> checkArea(List<OpeningBalanceLine> lines, OpeningBalanceContext ctx) {
        Set<Long> kept = new HashSet<>();
        Map<Long, BigDecimal> replaced = new HashMap<>();
        for (OpeningRow row : ctx.openingRows()) {
            if (row.consumed()) {
                kept.add(row.id());
            } else if (row.usedArea() != null && row.warehouseId() != null) {
                ctx.selfAndAncestors(row.warehouseId()).forEach(n -> replaced.merge(n.id(), row.usedArea(), BigDecimal::add));
            }
        }
        Map<Long, BigDecimal> added = new LinkedHashMap<>();
        for (OpeningBalanceLine line : lines) {
            if (line.getUsedArea() != null && line.getUsedArea().signum() > 0 && line.getWarehouseId() != null
                    && !(line.getId() != null && kept.contains(line.getId()))) {
                ctx.selfAndAncestors(line.getWarehouseId())
                        .forEach(n -> added.merge(n.id(), line.getUsedArea(), BigDecimal::add));
            }
        }
        List<String> errors = new ArrayList<>();
        lines.stream().map(OpeningBalanceLine::getWarehouseId).filter(added::containsKey).distinct().forEach(nodeId -> {
            BigDecimal delta = added.get(nodeId).subtract(replaced.getOrDefault(nodeId, BigDecimal.ZERO));
            BigDecimal capacity = ctx.locations().get(nodeId).usableArea();
            ctx.remainingArea().apply(nodeId).filter(remaining -> capacity != null && delta.compareTo(remaining) > 0)
                    .ifPresent(remaining -> errors.add(msg("openingBalance.validation.area", ctx.name(nodeId),
                            plain(capacity.subtract(remaining).add(delta)), plain(capacity))));
        });
        return errors;
    }

    private static String plain(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private String msg(String key, Object... args) {
        return messageHelper.getMessage(key, args);
    }
}
