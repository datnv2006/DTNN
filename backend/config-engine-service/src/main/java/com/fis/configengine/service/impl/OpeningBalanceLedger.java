package com.fis.configengine.service.impl;

import com.fis.configengine.model.request.OpeningBalanceLine;
import com.fis.configengine.model.response.OpeningBalanceDto.Goods;
import com.fis.configengine.repository.OpeningBalanceRepository;
import com.fis.configengine.repository.OpeningBalanceRepository.OpeningRow;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.repository.StockPostingRepository.Inventory;
import com.fis.core.helper.MessageHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Ghi số dư khởi tạo vào tồn kho: mỗi dòng là một lô {@code STOCK_INVENTORY_DETAIL} (QTY = OPENING_QTY, OPENING_DATE =
 * mốc chung, đơn giá, tích lượng m²) dưới dòng tồn (nút kho × mặt hàng) của {@link StockPostingRepository} — đúng chỗ
 * phiếu nhập kho ghi lô, nên phiếu xuất trừ được lô này như lô thường (lô số dư xuất hết vẫn giữ dòng SL 0 —
 * {@code StockPostingRepository.releaseLot}). {@code TOTAL_QTY} của dòng tồn đổi đúng bằng chênh lệch.
 *
 * <p>Lô đã có biến động trỏ vào (đã xuất / đang giữ) thì không sửa, không xóa — sửa sẽ làm sổ biến động lệch tồn.</p>
 */
@Component
@RequiredArgsConstructor
class OpeningBalanceLedger {

    private final OpeningBalanceRepository repository;
    private final StockPostingRepository stock;
    private final MessageHelper messageHelper;

    /** Dòng tồn (nút kho × mặt hàng) — khoá theo thứ tự để hai lần lưu không khoá chéo. */
    private record Key(Long warehouseId, Long goodsId) implements Comparable<Key> {
        @Override
        public int compareTo(Key o) {
            int c = warehouseId.compareTo(o.warehouseId);
            return c != 0 ? c : goodsId.compareTo(o.goodsId);
        }
    }

    /** Dòng gửi lên trỏ tới số dư không còn, hoặc đổi/xóa số dư đã phát sinh biến động. */
    List<String> checkExisting(List<OpeningBalanceLine> lines, Map<Long, OpeningRow> existing, OpeningBalanceContext ctx) {
        List<String> errors = new ArrayList<>();
        Set<Long> sent = new HashSet<>();
        for (int i = 0; i < lines.size(); i++) {
            OpeningBalanceLine line = lines.get(i);
            if (line.getId() == null) {
                continue;
            }
            sent.add(line.getId());
            OpeningRow row = existing.get(line.getId());
            if (row == null) {
                errors.add(messageHelper.getMessage("openingBalance.line.notFound", i + 1));
            } else if (row.consumed() && changed(row, line)) {
                errors.add(messageHelper.getMessage("openingBalance.line.consumed", i + 1));
            }
        }
        existing.values().stream().filter(r -> r.consumed() && !sent.contains(r.id())).forEach(r -> {
            Goods g = ctx.goods().get(r.goodsId());
            errors.add(messageHelper.getMessage("openingBalance.line.consumedDelete", ctx.name(r.warehouseId()),
                    g == null ? String.valueOf(r.goodsId()) : g.code()));
        });
        return errors;
    }

    /** Ghi chênh lệch so với các dòng đã lưu (đã qua {@link #checkExisting} + kiểm dòng). */
    void apply(List<OpeningBalanceLine> lines, Map<Long, OpeningRow> existing, LocalDate openingDate, String user) {
        Map<Key, BigDecimal> delta = new TreeMap<>();
        List<Long> deletes = new ArrayList<>();
        List<OpeningBalanceLine> updates = new ArrayList<>();
        List<OpeningBalanceLine> inserts = new ArrayList<>();
        Set<Long> sent = new HashSet<>();
        for (OpeningBalanceLine line : lines) {
            OpeningRow row = line.getId() == null ? null : existing.get(line.getId());
            if (row == null) {
                inserts.add(line);
                delta.merge(key(line), line.getQty(), BigDecimal::add);
                continue;
            }
            sent.add(row.id());
            if (!row.consumed()) {
                if (key(row).equals(key(line))) {
                    updates.add(line);
                    delta.merge(key(row), line.getQty().subtract(qty(row)), BigDecimal::add);
                } else {
                    deletes.add(row.id());
                    delta.merge(key(row), qty(row).negate(), BigDecimal::add);
                    inserts.add(line);
                    delta.merge(key(line), line.getQty(), BigDecimal::add);
                }
            }
        }
        existing.values().stream().filter(r -> !r.consumed() && !sent.contains(r.id())).forEach(r -> {
            deletes.add(r.id());
            delta.merge(key(r), qty(r).negate(), BigDecimal::add);
        });
        Map<Key, Inventory> inventories = new TreeMap<>();
        delta.keySet().forEach(k -> inventories.put(k, stock.lockInventory(k.warehouseId(), k.goodsId())
                .orElseGet(() -> stock.createInventory(k.warehouseId(), k.goodsId(), user))));
        deletes.forEach(repository::deleteOpening);
        updates.forEach(l -> repository.updateOpening(l.getId(), l.getQty(), l.getUnitPrice(), l.getUsedArea(), user));
        inserts.forEach(l -> repository.insertOpening(inventories.get(key(l)).id(), l.getQty(), l.getUnitPrice(),
                l.getUsedArea(), openingDate, user));
        delta.forEach((k, d) -> {
            Inventory inv = inventories.get(k);
            if (d.signum() != 0) {
                stock.saveQuantities(inv.id(), inv.totalQty().add(d), inv.holdQty(), user);
            }
        });
    }

    private static boolean changed(OpeningRow row, OpeningBalanceLine line) {
        return !key(row).equals(key(line)) || !same(row.unitPrice(), line.getUnitPrice())
                || !same(row.openingQty(), line.getQty()) || !same(row.usedArea(), line.getUsedArea());
    }

    private static boolean same(BigDecimal a, BigDecimal b) {
        if (a == null || b == null) {
            return a == null && b == null;
        }
        return a.compareTo(b) == 0;
    }

    private static BigDecimal qty(OpeningRow row) {
        return row.qty() == null ? BigDecimal.ZERO : row.qty();
    }

    private static Key key(OpeningRow row) {
        return new Key(row.warehouseId(), row.goodsId());
    }

    private static Key key(OpeningBalanceLine line) {
        return new Key(line.getWarehouseId(), line.getGoodsId());
    }
}
