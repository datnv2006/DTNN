package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.OpeningStock;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.StockLedgerService;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Ghi Tồn kho ban đầu của Bộ/Ngành vào sổ kho chung (md 0-ton-kho-ban-dau-bo-nganh.md: "ghi vào sổ kho / tồn kho chung"),
 * để Tồn kho thực hiện = Tồn đầu + Σ Nhập − Σ Xuất. Mỗi dòng OPENING_STOCK ↔ 1 STOCK_MOVEMENT loại OPENING; không có
 * cột nối vì (kho, hàng) xác định đúng một STOCK_INVENTORY và mỗi STOCK_INVENTORY tối đa một dòng OPENING đang hiệu lực
 * (UX_STOCK_MOVEMENT_OPENING, database-design.md §OPENING_STOCK). Sửa = điều chỉnh/ghi lại lên cùng dòng; xóa = xóa cứng.
 *
 * <p>Mọi thao tác KHÓA dòng STOCK_INVENTORY (theo id tăng dần) trước khi đọc bất cứ thứ gì của tồn — đọc rồi mới khóa sẽ
 * để persistence context giữ giá trị cũ và ghi đè TOTAL_QTY.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
class OpeningStockLedger {

    private static final List<String> TRADE_TYPES = List.of(StockLedgerService.IMPORT, StockLedgerService.EXPORT);

    private final StockLedgerService ledger;
    private final StockInventoryRepository inventoryRepository;
    private final StockMovementRepository movementRepository;
    private final MessageHelper messageHelper;

    /** Ghi tồn đầu của dòng vừa lưu vào sổ kho. */
    void post(OpeningStock stock) {
        ledger.post(request(stock, null));
        log.info("Ghi sổ kho tồn đầu: openingStockId={}", stock.getId());
    }

    /**
     * Cập nhật sổ kho theo dòng đã sửa. Đổi Kho/Tên hàng bị chặn khi (kho, hàng) cũ đã có nhập/xuất. Cùng kho + hàng thì
     * điều chỉnh tại chỗ (chỉ đổi Ghi chú thì không động tới tồn/lô). Dòng chưa từng được ghi sổ thì ghi mới.
     *
     * @param before ảnh chụp dòng TRƯỚC khi sửa
     */
    void repost(OpeningStock before, OpeningStock after) {
        Optional<Long> oldInventory = inventoryId(before);
        ledger.lockInventories(Arrays.asList(oldInventory.orElse(null), inventoryId(after).orElse(null)));
        boolean sameLocation = Objects.equals(before.getWarehouseId(), after.getWarehouseId())
                && Objects.equals(before.getGoodsId(), after.getGoodsId());
        if (!sameLocation) {
            assertNoTrade(oldInventory);
        }
        Optional<StockMovement> current = findOpening(oldInventory);
        if (current.isEmpty()) {
            ledger.post(request(after, null));
            return;
        }
        StockMovement mv = current.get();
        if (sameLocation && sameLedgerFields(before, after)) {
            mv.setDescription(after.getNote());
            mv.setUpdatedBy(CoreUtils.getUsername());
            mv.setUpdatedAt(LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH));
            movementRepository.save(mv);
        } else if (sameLocation) {
            ledger.adjust(request(after, mv.getMovementId()));
        } else {
            ledger.reverse(mv.getMovementId(), CoreUtils.getUsername());
            ledger.post(request(after, mv.getMovementId()));
        }
        log.info("Ghi lại sổ kho tồn đầu: openingStockId={}, movementId={}", after.getId(), mv.getMovementId());
    }

    /** Xóa cứng dòng sổ kho của tồn đầu; chặn khi (kho, hàng) đã có nhập/xuất. */
    void remove(OpeningStock stock) {
        Optional<Long> inventory = inventoryId(stock);
        ledger.lockInventories(Arrays.asList(inventory.orElse(null)));
        assertNoTrade(inventory);
        findOpening(inventory).ifPresent(mv -> ledger.delete(mv.getMovementId(), CoreUtils.getUsername()));
        log.info("Xóa dòng sổ kho tồn đầu: openingStockId={}", stock.getId());
    }

    /** Chỉ lấy id (không nạp entity) để khóa trước khi đọc. */
    private Optional<Long> inventoryId(OpeningStock s) {
        return inventoryRepository.findIdByWarehouseIdAndGoodsId(s.getWarehouseId(), s.getGoodsId());
    }

    private void assertNoTrade(Optional<Long> inventoryId) {
        boolean traded = inventoryId.isPresent() && movementRepository
                .existsByStockInventoryIdAndMovementTypeInAndMovementStatus(inventoryId.get(), TRADE_TYPES,
                        StockLedgerService.STATUS_APPROVED);
        if (traded) {
            throw new ValidationException(messageHelper.getMessage("openingStock.validation.hasMovements"));
        }
    }

    private Optional<StockMovement> findOpening(Optional<Long> inventoryId) {
        return inventoryId.flatMap(id -> movementRepository.findFirstByStockInventoryIdAndMovementTypeAndMovementStatus(
                id, StockLedgerService.OPENING, StockLedgerService.STATUS_APPROVED));
    }

    private static boolean sameLedgerFields(OpeningStock a, OpeningStock b) {
        return Objects.equals(a.getOpeningDate(), b.getOpeningDate())
                && a.getQty().compareTo(b.getQty()) == 0 && a.getUnitPrice().compareTo(b.getUnitPrice()) == 0;
    }

    private static StockLedgerPostRequest request(OpeningStock s, Long movementId) {
        return StockLedgerPostRequest.builder().movementType(StockLedgerService.OPENING).movementId(movementId)
                .warehouseId(s.getWarehouseId()).goodsId(s.getGoodsId())
                .movementDate(s.getOpeningDate().atStartOfDay()).description(s.getNote()).user(CoreUtils.getUsername())
                .lines(List.of(StockLedgerPostRequest.Line.builder().qty(s.getQty()).unitPrice(s.getUnitPrice()).build()))
                .build();
    }
}
