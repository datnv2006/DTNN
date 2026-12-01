package com.fis.configengine.service.impl;

import com.fis.configengine.constants.OpeningBalanceConstants;
import com.fis.configengine.model.response.OpeningBalanceDto.Goods;
import com.fis.configengine.model.response.OpeningBalanceDto.Location;
import com.fis.configengine.repository.OpeningBalanceRepository.OpeningRow;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dữ liệu tra cứu dùng chung cho kiểm tra dòng số dư (lưu tay và nhập Excel): cây kho, mặt hàng, tồn từ phiếu đang có.
 *
 * @param openingRows   dòng số dư khởi tạo đang lưu (sẽ được thay khi lưu / nhập Excel)
 * @param stockedGoods  mặt hàng đang có tồn từ phiếu tại mỗi nút kho
 * @param remainingArea Tích lượng kho còn lại (m²) của MỘT vị trí theo nguồn dùng chung với chứng từ nhập (gồm cả dòng số
 *                      dư đang lưu); rỗng = vị trí chưa khai m² / chưa cấu hình nguồn ⇒ không chặn
 */
record OpeningBalanceContext(Map<Long, Location> locations, Map<Long, Goods> goods,
                             List<OpeningRow> openingRows, Map<Long, List<Long>> stockedGoods,
                             Set<Long> compartmentsWithLots, Function<Long, Optional<BigDecimal>> remainingArea) {

    static OpeningBalanceContext of(List<Location> locations, List<Goods> goods, List<OpeningRow> openingRows,
                                    Map<Long, List<Long>> stockedGoods,
                                    Function<Long, Optional<BigDecimal>> remainingArea) {
        Map<Long, Location> byId = locations.stream().collect(Collectors.toMap(Location::id, Function.identity(),
                (a, b) -> a, java.util.LinkedHashMap::new));
        Set<Long> withLots = new HashSet<>();
        locations.stream().filter(l -> OpeningBalanceConstants.LEVEL_LOT.equals(l.level()) && l.parentId() != null)
                .forEach(l -> withLots.add(l.parentId()));
        return new OpeningBalanceContext(byId, goods.stream().collect(Collectors.toMap(Goods::id, Function.identity())),
                openingRows, stockedGoods, withLots, remainingArea);
    }

    /** Nút đó và mọi nút cha trong cây đang nạp (Lô → Ngăn → Nhà kho … → Điểm kho). */
    List<Location> selfAndAncestors(Long nodeId) {
        List<Location> chain = new ArrayList<>();
        Location node = locations.get(nodeId);
        int guard = 0;
        while (node != null && guard++ < 50) {
            chain.add(node);
            node = node.parentId() == null ? null : locations.get(node.parentId());
        }
        return chain;
    }

    boolean isStockLocation(Location node) {
        return node != null && (OpeningBalanceConstants.LEVEL_COMPARTMENT.equals(node.level())
                || OpeningBalanceConstants.LEVEL_LOT.equals(node.level()));
    }

    String name(Long nodeId) {
        Location node = locations.get(nodeId);
        return node == null ? String.valueOf(nodeId) : node.name();
    }
}
