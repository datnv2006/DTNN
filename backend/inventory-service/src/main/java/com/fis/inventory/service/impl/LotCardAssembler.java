package com.fis.inventory.service.impl;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.LotCardDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.LotCardDetailRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.fis.inventory.service.impl.LotCardValues.date;
import static com.fis.inventory.service.impl.LotCardValues.decimal;
import static com.fis.inventory.service.impl.LotCardValues.id;
import static com.fis.inventory.service.impl.LotCardValues.text;

/**
 * Dựng {@link LotCardDto} từ dòng truy vấn của {@code LotCardRepository} — tên các cấp kho, sổ kho đối chiếu, mặt hàng, phương
 * thức bảo quản, thủ kho, serial, mã QR. Các thẻ đã qua phân quyền dữ liệu nên thông tin đi kèm tra không chịu bộ lọc
 * ({@code runUnscoped}), kẻo thẻ mất tên kho/số QĐ chỉ vì người xem không được xem văn bản cấp trên.
 */
@Component
@RequiredArgsConstructor
public class LotCardAssembler {

    static final String FULL_STOCK_PREFIX = "B-";
    static final String RECEIPT_PREFIX = "V-";

    private final LotCardDetailRepository detail;
    private final WarehouseTreeHelper tree;
    private final LotCardKeeperResolver keepers;
    private final LotCardQrRenderer qr;
    private final LotCardSettings settings;

    /** Dòng BB nhập đầy kho: [id, số BB, ngày bắt đầu, ngày kết thúc, lô, ngăn, số QĐ, số lượng, số bao, tên hàng]. */
    public List<LotCardDto> fullStock(List<Object[]> rows, boolean withQr) {
        List<LotCardDto> cards = new ArrayList<>();
        for (Object[] row : rows) {
            Long lot = id(row[4]);
            cards.add(LotCardDto.builder()
                    .key(FULL_STOCK_PREFIX + ((Number) row[0]).longValue())
                    .sourceDocNo(text(row[1])).startDate(date(row[2])).endDate(date(row[3]))
                    .warehouseId(lot == null ? id(row[5]) : lot).decisionNo(text(row[6]))
                    .qty(decimal(row[7])).bagQty(decimal(row[8])).goodsName(text(row[9]))
                    .build());
        }
        return DataScopeContext.runUnscoped(() -> {
            applyLedger(cards);
            complete(cards, Map.of(), withQr);
            return cards;
        });
    }

    /** Dòng sổ kho Vật tư: [lô, id QĐ, mặt hàng, ngày PNK sớm nhất, muộn nhất, tổng số lượng]. */
    public List<LotCardDto> receipts(List<Object[]> rows, boolean withQr) {
        List<LotCardDto> cards = new ArrayList<>();
        Map<String, Long> decisionIds = new HashMap<>();
        for (Object[] row : rows) {
            Long lot = id(row[0]);
            Long decision = id(row[1]);
            decisionIds.put(receiptKey(lot, decision, id(row[2])), decision);
            Long goods = id(row[2]);
            BigDecimal qty = decimal(row[5]);
            cards.add(LotCardDto.builder().equipment(true)
                    .key(receiptKey(lot, decision, goods)).warehouseId(lot).goodsId(goods)
                    .startDate(date(row[3])).endDate(date(row[4])).qty(qty).ledgerQty(qty)
                    .build());
        }
        return DataScopeContext.runUnscoped(() -> {
            Map<String, List<String>> serials = serials(rows);
            applyDecisionNos(cards, decisionIds);
            cards.forEach(c -> c.setSerialCount(serials.getOrDefault(c.getKey(), List.of()).size()));
            complete(cards, serials, withQr);
            return cards;
        });
    }

    static String receiptKey(Long lot, Long decision, Long goods) {
        return RECEIPT_PREFIX + lot + "-" + decision + "-" + goods;
    }

    /** Tên kho, mặt hàng, phương thức bảo quản, thủ kho, QR — phần chung 2 loại thẻ. */
    private void complete(List<LotCardDto> cards, Map<String, List<String>> serials, boolean withQr) {
        Map<Long, Warehouse> nodes = tree.ancestorsOf(cards.stream().map(LotCardDto::getWarehouseId).toList());
        Map<String, LotCardKeeperResolver.Target> targets = new LinkedHashMap<>();
        for (LotCardDto card : cards) {
            Warehouse node = nodes.get(card.getWarehouseId());
            card.setWarehouseCode(node == null ? null : node.getCode());
            card.setBranchName(WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BRANCH));
            card.setSiteName(WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.SITE));
            card.setBuildingName(WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.BUILDING));
            card.setCompartmentName(WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.COMPARTMENT));
            card.setLotName(WarehouseTreeHelper.nameAt(node, nodes, WarehouseTreeHelper.LOT));
            targets.put(card.getKey(), new LotCardKeeperResolver.Target(card.getKey(), card.getWarehouseId(),
                    WarehouseTreeHelper.idAt(node, nodes, WarehouseTreeHelper.SITE), card.getDecisionNo()));
        }
        applyGoods(cards);
        Map<String, String> keeperNames = keepers.resolve(targets.values());
        for (LotCardDto card : cards) {
            card.setKeeperName(keeperNames.get(card.getKey()));
            if (withQr) {
                card.setQrImage(qr.render(card, serials.getOrDefault(card.getKey(), List.of())));
            }
        }
    }

    /** Lương thực · Muối: sổ kho lô × số QĐ (đối chiếu Khối lượng) + mặt hàng của lô. */
    private void applyLedger(List<LotCardDto> cards) {
        Set<Long> lots = new LinkedHashSet<>();
        cards.stream().map(LotCardDto::getWarehouseId).filter(Objects::nonNull).forEach(lots::add);
        if (lots.isEmpty()) {
            return;
        }
        Map<String, Object[]> ledger = new HashMap<>();
        for (Object[] row : detail.ledger(settings.receiptDocTypes(), lots)) {
            ledger.put(id(row[0]) + "|" + Objects.toString(row[1], "").trim(), row);
        }
        for (LotCardDto card : cards) {
            Object[] row = ledger.get(card.getWarehouseId() + "|" + Objects.toString(card.getDecisionNo(), "").trim());
            if (row != null) {
                card.setGoodsId(id(row[2]));
                card.setLedgerQty(decimal(row[3]));
            }
        }
    }

    private void applyDecisionNos(List<LotCardDto> cards, Map<String, Long> decisionIds) {
        Set<Long> ids = new LinkedHashSet<>(decisionIds.values());
        ids.remove(null);
        Map<Long, String> numbers = new HashMap<>();
        if (!ids.isEmpty()) {
            detail.docNos(ids).forEach(r -> numbers.put(id(r[0]), text(r[1])));
        }
        cards.forEach(c -> c.setDecisionNo(numbers.get(decisionIds.get(c.getKey()))));
    }

    private void applyGoods(List<LotCardDto> cards) {
        Set<Long> ids = new LinkedHashSet<>();
        cards.stream().map(LotCardDto::getGoodsId).filter(Objects::nonNull).forEach(ids::add);
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Object[]> goods = new HashMap<>();
        detail.goods(ids).forEach(r -> goods.put(id(r[0]), r));
        Map<Long, List<String>> methods = new HashMap<>();
        String attribute = settings.storageMethodAttribute();
        if (!attribute.isEmpty()) {
            for (Object[] r : detail.attribute(attribute, ids)) {
                String label = text(r[1]);
                if (label != null && !label.isBlank()) {
                    methods.computeIfAbsent(id(r[0]), k -> new ArrayList<>()).add(label.trim());
                }
            }
        }
        for (LotCardDto card : cards) {
            Object[] row = goods.get(card.getGoodsId());
            if (row != null) {
                card.setGoodsName(card.getGoodsName() == null || card.getGoodsName().isBlank() ? text(row[1])
                        : card.getGoodsName());
                card.setGoodsSpec(text(row[2]) == null || text(row[2]).isBlank() ? text(row[1]) : text(row[2]));
                if (card.isEquipment()) {
                    card.setUom(text(row[3]));
                }
            }
            List<String> labels = methods.get(card.getGoodsId());
            card.setStorageMethod(labels == null ? null : String.join(", ", labels));
        }
    }

    /** Khoá thẻ → serial theo thứ tự; chỉ thẻ Vật tư. */
    private Map<String, List<String>> serials(List<Object[]> rows) {
        Set<Long> lots = new LinkedHashSet<>();
        Set<Long> decisions = new LinkedHashSet<>();
        for (Object[] row : rows) {
            lots.add(id(row[0]));
            decisions.add(id(row[1]));
        }
        lots.remove(null);
        decisions.remove(null);
        Map<String, List<String>> serials = new HashMap<>();
        if (lots.isEmpty() || decisions.isEmpty()) {
            return serials;
        }
        for (Object[] r : detail.serials(settings.receiptDocTypes(), lots, decisions)) {
            serials.computeIfAbsent(receiptKey(id(r[0]), id(r[1]), id(r[2])), k -> new ArrayList<>()).add(text(r[3]));
        }
        return serials;
    }
}
