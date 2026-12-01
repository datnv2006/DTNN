package com.fis.inventory.service.impl;

import com.fis.common.model.response.FieldErrorDetail;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.inventory.entity.StockInventory;
import com.fis.inventory.entity.StockInventoryDetail;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.model.response.MinistryValidationException;
import com.fis.inventory.repository.MinistryExportLotRepository;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.service.StockLedgerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * Ghi một bản ghi Nhập/Xuất Bộ/Ngành vào sổ kho chung. Nhập: một lô tồn mới. Xuất: chặn xuất vượt Tồn kho thực hiện
 * (= Tồn kho ban đầu + Σ Nhập − Σ Xuất của đúng Bộ + Danh mục + Tên hàng + Kho dự trữ đã chọn — chính là
 * STOCK_INVENTORY.TOTAL_QTY của (kho, hàng), nên đã gồm tồn đầu) rồi trừ lô nhập trước xuất trước (FIFO).
 */
@Slf4j
@Component
@RequiredArgsConstructor
class MinistryMovementWriter {

    private final StockLedgerService ledger;
    private final StockInventoryRepository inventoryRepository;
    private final MinistryExportLotRepository lotRepository;
    private final MessageHelper messageHelper;

    /** Ghi bản ghi mới vào sổ kho. */
    StockMovement post(MinistryRecord rec, MinistryDirection direction) {
        return ledger.post(request(rec, direction, null, lines(rec, direction)));
    }

    /**
     * Sửa, giữ CHÍNH dòng STOCK_MOVEMENT (MOVEMENT_ID, Ngày tạo, Người tạo). Khóa các dòng tồn liên quan theo id tăng dần
     * trước tiên. Nhập cùng kho + hàng: điều chỉnh tại chỗ theo chênh lệch (sửa được cả khi lô đã xuất bớt, miễn số
     * lượng mới không thấp hơn phần đã xuất). Còn lại: hoàn tác rồi ghi lại — kiểm tra tồn khi xuất tính SAU khi hoàn
     * tác nên không tính bản ghi đang sửa; đổi kho/hàng mà lô nhập đã xuất bớt thì bị chặn.
     *
     * @param old dòng hiện tại (đã khóa)
     */
    StockMovement replace(StockMovement old, MinistryRecord rec, MinistryDirection direction) {
        Long newInventoryId = inventoryRepository.findIdByWarehouseIdAndGoodsId(rec.warehouseId(), rec.goodsId())
                .orElse(null);
        ledger.lockInventories(Arrays.asList(old.getStockInventoryId(), newInventoryId));
        boolean sameTarget = Objects.equals(old.getWarehouseId(), rec.warehouseId())
                && Objects.equals(old.getGoodsId(), rec.goodsId());
        if (direction.isImport() && sameTarget) {
            return ledger.adjust(request(rec, direction, old.getMovementId(), lines(rec, direction)));
        }
        ledger.reverse(old.getMovementId(), CoreUtils.getUsername());
        return ledger.post(request(rec, direction, old.getMovementId(), lines(rec, direction)));
    }

    private static StockLedgerPostRequest request(MinistryRecord r, MinistryDirection direction, Long movementId,
                                                  List<StockLedgerPostRequest.Line> lines) {
        String note = r.note() == null || r.note().isBlank() ? null : r.note().trim();
        return StockLedgerPostRequest.builder().movementType(direction.ledgerType)
                .movementId(movementId).warehouseId(r.warehouseId()).goodsId(r.goodsId())
                .method(r.method().trim()).movementDate(r.date().atStartOfDay()).description(note)
                .user(CoreUtils.getUsername()).lines(lines).build();
    }

    private List<StockLedgerPostRequest.Line> lines(MinistryRecord r, MinistryDirection direction) {
        return direction.isImport()
                ? List.of(StockLedgerPostRequest.Line.builder().qty(r.qty()).unitPrice(r.unitPrice()).build())
                : fifoLines(r);
    }

    /** Khóa dòng tồn trước, chặn vượt tồn, rồi chia số lượng xuất qua các lô theo FIFO; đơn giá mỗi dòng = đơn giá xuất. */
    private List<StockLedgerPostRequest.Line> fifoLines(MinistryRecord r) {
        BigDecimal qty = r.qty();
        StockInventory inv = inventoryRepository.lockByWarehouseIdAndGoodsId(r.warehouseId(), r.goodsId()).orElse(null);
        // Tồn khả dụng = tổng tồn − số đang giữ (HOLD_QTY).
        BigDecimal onHand = inv == null ? BigDecimal.ZERO : nz(inv.getTotalQty()).subtract(nz(inv.getHoldQty()));
        if (inv == null || qty.compareTo(onHand) > 0) {
            throw overStock(qty, onHand);
        }
        List<StockLedgerPostRequest.Line> lines = new ArrayList<>();
        BigDecimal remaining = qty;
        List<StockInventoryDetail> lots = lotRepository
                .findByStockInventoryIdAndQtyGreaterThanOrderByCreatedAtAscStockInventoryDetailIdAsc(
                        inv.getStockInventoryId(), BigDecimal.ZERO);
        for (StockInventoryDetail lot : lots) {
            if (remaining.signum() == 0) {
                break;
            }
            BigDecimal take = lot.getQty().min(remaining);
            lines.add(StockLedgerPostRequest.Line.builder().stockInventoryDetailId(lot.getStockInventoryDetailId())
                    .qty(take).unitPrice(r.unitPrice()).build());
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            // Tổng tồn lớn hơn tổng lô: dữ liệu tồn lệch, không xuất được phần thiếu.
            log.warn("Tồn kho tổng {} lớn hơn tổng lô khả dụng, thiếu {} (kho={}, hàng={})", onHand, remaining,
                    r.warehouseId(), r.goodsId());
            throw overStock(qty, qty.subtract(remaining));
        }
        return lines;
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private MinistryValidationException overStock(BigDecimal qty, BigDecimal onHand) {
        String message = messageHelper.getMessage("ministryExport.overStock", qty.stripTrailingZeros().toPlainString(),
                onHand.stripTrailingZeros().toPlainString());
        return new MinistryValidationException(List.of(FieldErrorDetail.builder()
                .field(MinistryRecordValidator.F_QTY).code("EXCEEDS_AVAILABLE_QUANTITY").message(message).build()));
    }
}
