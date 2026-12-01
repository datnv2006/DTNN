package com.fis.configengine.service.impl;

import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.repository.StockPostingRepository.Detail;
import com.fis.configengine.repository.StockPostingRepository.Inventory;
import com.fis.configengine.repository.StockPostingRepository.Movement;
import com.fis.configengine.repository.StockPostingRepository.MovementDetail;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Phần ghi DÒNG CHI TIẾT của sổ kho ({@code STOCK_INVENTORY_DETAIL} + {@code STOCK_MOVEMENT_DETAIL}) và việc hủy /
 * hoàn kho — tách khỏi {@link StockPostingServiceImpl} để mỗi lớp giữ một việc.
 *
 * <p>Quy ước theo database-design.md §STOCK_INVENTORY: xuất THƯỜNG xoá dòng chi tiết; xuất bảo hành / sửa chữa giữ
 * dòng, đổi {@code GOODS_CONDITION=OUT_FOR_SERVICE} + ghi {@code EXPORT_VOUCHER_NO}; nhập về sau bảo hành dựng lại
 * {@code NORMAL}, tăng {@code SERVICE_COUNT}, giữ số phiếu xuất của lần đi gần nhất.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockPostingWriter {

    private static final String OUT_FOR_SERVICE = "OUT_FOR_SERVICE";
    private static final String NORMAL = "NORMAL";
    private static final String HOLD = "HOLD";

    private final StockPostingRepository repository;
    private final MessageHelper messageHelper;

    /** Kết quả nhận hàng vào kho: dòng chi tiết đã ghi + dòng XUẤT đã sinh ra lần nhập về (nếu có). */
    record Received(Long fromMovementId, List<MovementDetail> details) {
    }

    private ValidationException movedSerial(String serial) {
        return new ValidationException(messageHelper.getMessage("stock.cancel.serialMoved", serial));
    }

    /**
     * Phiếu nhập: serial mới → dòng chi tiết mới; serial đang đi bảo hành → về kho; hàng rời → một lô mới. {@code usedArea}
     * (tích lượng kho sử dụng của nhóm, có thể NULL) chia theo SL cho các dòng — xem {@link StockUsedArea}.
     */
    Received receive(Long inventoryId, StockDocLines.Group g, BigDecimal usedArea, String docNo, String user) {
        List<BigDecimal> weights = new ArrayList<>();
        g.serials().forEach(s -> weights.add(BigDecimal.ONE));
        weights.add(g.bulkQty());
        List<BigDecimal> areas = StockUsedArea.split(usedArea, weights);
        List<MovementDetail> details = new ArrayList<>();
        Long fromMovement = null;
        for (int i = 0; i < g.serials().size(); i++) {
            String serial = g.serials().get(i);
            BigDecimal area = areas.get(i);
            Optional<Detail> existing = repository.serialDetail(inventoryId, serial, false);
            if (existing.isPresent() && !OUT_FOR_SERVICE.equals(existing.get().condition())) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.duplicate", serial));
            }
            Long detailId;
            if (existing.isPresent()) {
                detailId = existing.get().id();
                fromMovement = Objects.requireNonNullElse(fromMovement,
                        repository.lastApprovedExportOf(detailId).orElse(null));
                repository.setDetailCondition(detailId, NORMAL, existing.get().exportVoucherNo(), 1, user);
                repository.addDetailArea(detailId, area, user);
            } else {
                detailId = repository.insertDetail(new StockPostingRepository.NewDetail(inventoryId, serial,
                        BigDecimal.ONE, g.unitPrice(), docNo, StockPostingRepository.Warranty.NONE, area), user);
            }
            details.add(new MovementDetail(detailId, serial, BigDecimal.ONE, area));
        }
        if (g.bulkQty().signum() > 0) {
            BigDecimal area = areas.getLast();
            Long lotId = repository.insertDetail(new StockPostingRepository.NewDetail(inventoryId, null,
                    g.bulkQty(), g.unitPrice(), docNo, StockPostingRepository.Warranty.NONE, area), user);
            details.add(new MovementDetail(lotId, null, g.bulkQty(), area));
        }
        return new Received(fromMovement, details);
    }

    /** Phiếu xuất được duyệt: serial ra khỏi kho — xuất thường xoá dòng, bảo hành/sửa chữa đổi tình trạng. */
    void dispatchSerials(Long movementId, boolean forService, String docNo, String user) {
        for (MovementDetail d : repository.movementDetails(movementId)) {
            if (d.serialNo() == null || d.detailId() == null) {
                continue;
            }
            if (forService) {
                repository.setDetailCondition(d.detailId(), OUT_FOR_SERVICE, docNo, 0, user);
            } else {
                repository.deleteDetail(d.detailId());
            }
        }
    }

    /** Trừ hàng rời theo lô nhập trước xuất trước, ghi phần đã trừ của từng lô vào dòng con của biến động. */
    void consumeLots(Long inventoryId, Long movementId, BigDecimal qty, BigDecimal unitPrice, String user) {
        BigDecimal remaining = qty;
        for (Detail lot : repository.lots(inventoryId)) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal take = lot.qty().min(remaining);
            BigDecimal left = lot.qty().subtract(take);
            if (left.signum() == 0) {
                repository.releaseLot(lot.id(), user);
            } else {
                repository.setDetailQty(lot.id(), left, user);
            }
            repository.insertMovementDetail(movementId, lot.id(), null, take.negate(), unitPrice, user);
            remaining = remaining.subtract(take);
        }
        if (remaining.signum() > 0) {
            // Tổng tồn đã kiểm đủ trước khi trừ; thiếu ở đây = dữ liệu tồn cũ chưa có dòng chi tiết lô (DEV 14/10:
            // dòng tồn 500 mà 0 dòng lô). Không chặn nghiệp vụ, nhưng để lại dấu vết để đối soát.
            log.warn("Lô chi tiết thiếu {} so với SL cần trừ: STOCK_INVENTORY_ID={}, MOVEMENT_ID={}", remaining,
                    inventoryId, movementId);
        }
    }

    /**
     * Chứng từ bị từ chối / hủy: HOLD → CANCEL (nhả phần giữ); APPROVED → CANCEL + hoàn kho, rồi kéo số dư các dòng
     * APPROVED ghi sau về đúng chuỗi. Nhập đã bị dùng (xuất/giữ) quá phần còn lại thì không cho hủy.
     */
    void cancel(Movement m, String docNo, String user) {
        Inventory inv = repository.lockInventory(m.inventoryId());
        BigDecimal qty = m.totalQty().abs();
        if (HOLD.equals(m.status())) {
            repository.saveQuantities(inv.id(), inv.totalQty(), inv.holdQty().subtract(qty).max(BigDecimal.ZERO), user);
            repository.cancelMovement(m.id(), user);
            return;
        }
        if ("IMPORT".equals(m.type()) && qty.compareTo(inv.available()) > 0) {
            throw new ValidationException(messageHelper.getMessage("stock.cancel.alreadyUsed",
                    inv.available().stripTrailingZeros().toPlainString(), qty.stripTrailingZeros().toPlainString()));
        }
        for (MovementDetail d : repository.movementDetails(m.id())) {
            if ("IMPORT".equals(m.type())) {
                undoReceive(inv.id(), d, docNo, user);
            } else {
                undoDispatch(inv.id(), d, docNo, user);
            }
        }
        repository.saveQuantities(inv.id(), inv.totalQty().subtract(m.totalQty()), inv.holdQty(), user);
        // Dời số dư TRƯỚC khi đổi trạng thái: truy vấn dời cần APPROVED_AT của chính dòng này.
        repository.shiftLaterBalances(inv.id(), m.id(), m.totalQty().negate());
        repository.cancelMovement(m.id(), user);
    }

    /**
     * Dòng XUẤT đã chốt serial → trả về HOLD (người dùng sửa lại màn Xuất hàng theo serial — xuat-hang-theo-serial.md
     * BR6): hoàn tồn, dựng lại serial, bỏ dòng con; phần giữ của phiếu xuất quay về như trước khi chốt.
     */
    void reopen(Movement m, String voucherDocNo, String user) {
        Inventory inv = repository.lockInventory(m.inventoryId());
        BigDecimal qty = m.totalQty().abs();
        for (MovementDetail d : repository.movementDetails(m.id())) {
            undoDispatch(inv.id(), d, voucherDocNo, user);
        }
        repository.deleteMovementDetails(m.id());
        repository.saveQuantities(inv.id(), inv.totalQty().add(qty), inv.holdQty().add(qty), user);
        repository.shiftLaterBalances(inv.id(), m.id(), qty);
        repository.reopenMovement(m.id(), user);
    }

    private void undoReceive(Long inventoryId, MovementDetail d, String docNo, String user) {
        Optional<Detail> detail = repository.detailById(d.detailId());
        if (d.serialNo() != null) {
            // Serial phải còn NGUYÊN trong kho (chưa xuất, chưa đi bảo hành, chưa bị giữ) mới hoàn được.
            Detail x = detail.filter(found -> found.condition() == null || NORMAL.equals(found.condition()))
                    .filter(found -> repository.serialDetail(inventoryId, found.serialNo(), true).isPresent())
                    .orElseThrow(() -> movedSerial(d.serialNo()));
            // Serial nhập mới bởi chính phiếu này thì xoá; serial về từ bảo hành thì trả lại trạng thái đang đi.
            if (Objects.equals(docNo, x.importVoucherNo())) {
                repository.deleteDetail(x.id());
            } else {
                repository.setDetailCondition(x.id(), OUT_FOR_SERVICE, x.exportVoucherNo(), -1, user);
                repository.addDetailArea(x.id(), StockUsedArea.negate(d.usedArea()), user);
            }
            return;
        }
        // Lô của CHÍNH phiếu phải còn đủ số đã nhập (hanx chốt 22/10). Trước đây phần thiếu trừ bù sang lô khác mà không
        // ghi dòng biến động ⇒ tồn theo lô dựng từ sổ biến động (API Liên danh) báo dư đúng phần trừ bù.
        BigDecimal left = detail.map(Detail::qty).orElse(BigDecimal.ZERO);
        if (detail.isEmpty() || left.compareTo(d.qty()) < 0) {
            throw new ValidationException(messageHelper.getMessage("stock.cancel.alreadyUsed",
                    left.stripTrailingZeros().toPlainString(), d.qty().stripTrailingZeros().toPlainString()));
        }
        Detail x = detail.get();
        if (left.compareTo(d.qty()) == 0) {
            repository.deleteDetail(x.id());
        } else {
            repository.setDetailQty(x.id(), left.subtract(d.qty()), user);
            repository.addDetailArea(x.id(), StockUsedArea.negate(d.usedArea()), user);
        }
    }

    private void undoDispatch(Long inventoryId, MovementDetail d, String docNo, String user) {
        BigDecimal qty = d.qty().abs();
        Optional<Detail> detail = repository.detailById(d.detailId());
        if (d.serialNo() != null) {
            if (detail.isPresent()) {
                // Xuất bảo hành/sửa chữa: serial phải đang đi theo CHÍNH phiếu này (chưa về kho).
                Detail x = detail.get();
                if (!OUT_FOR_SERVICE.equals(x.condition()) || !Objects.equals(docNo, x.exportVoucherNo())) {
                    throw movedSerial(d.serialNo());
                }
                repository.setDetailCondition(x.id(), NORMAL, null, 0, user);
            } else {
                // Xuất thường: serial đã được nhập lại bằng phiếu khác thì không dựng bản trùng.
                if (repository.serialDetail(inventoryId, d.serialNo(), false).isPresent()) {
                    throw movedSerial(d.serialNo());
                }
                repository.restoreDetail(d.detailId(), inventoryId, d.serialNo(), BigDecimal.ONE, user);
            }
            return;
        }
        if (detail.isPresent()) {
            repository.setDetailQty(detail.get().id(), detail.get().qty().add(qty), user);
        } else {
            repository.restoreDetail(d.detailId(), inventoryId, null, qty, user);
        }
    }

}
