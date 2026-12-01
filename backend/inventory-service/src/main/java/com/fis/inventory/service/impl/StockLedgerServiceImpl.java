package com.fis.inventory.service.impl;

import com.fis.common.constants.ZoneIdConstants;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.entity.StockInventory;
import com.fis.inventory.entity.StockInventoryDetail;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.StockMovementDetail;
import com.fis.inventory.model.request.StockLedgerPostRequest;
import com.fis.inventory.repository.StockInventoryDetailRepository;
import com.fis.inventory.repository.StockInventoryRepository;
import com.fis.inventory.repository.StockMovementDetailRepository;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.service.StockLedgerService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

@Slf4j
@Service
@RequiredArgsConstructor
public class StockLedgerServiceImpl implements StockLedgerService {

    private static final String LOT_NOT_FOUND = "stockLedger.lot.notFound";

    private final StockInventoryRepository inventoryRepository;
    private final StockInventoryDetailRepository inventoryDetailRepository;
    private final StockMovementRepository movementRepository;
    private final StockMovementDetailRepository movementDetailRepository;
    private final MessageHelper messageHelper;

    @Override
    @Transactional
    public StockMovement post(StockLedgerPostRequest req) {
        return doPost(req);
    }

    /** Thân của {@link #post}: {@code adjust} gọi thẳng để cùng một giao dịch, không đi vòng qua {@code this}. */
    private StockMovement doPost(StockLedgerPostRequest req) {
        validate(req);
        boolean inbound = StockLedgerService.isInbound(req.getMovementType());
        log.info("Ghi sổ kho: loại={}, kho={}, hàng={}, ghi lên dòng={}", req.getMovementType(),
                req.getWarehouseId(), req.getGoodsId(), req.getMovementId());
        BigDecimal total = req.getLines().stream().map(StockLedgerPostRequest.Line::getQty)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal signed = inbound ? total : total.negate();
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        StockMovement existing = req.getMovementId() == null ? null : findMovement(req.getMovementId());
        LocalDateTime createdAt = existing != null ? existing.getCreatedAt() : now;
        String createdBy = existing != null ? existing.getCreatedBy() : req.getUser();

        StockInventory inv = lockOrCreate(req, inbound, now);
        BigDecimal balance = nz(inv.getTotalQty());
        // Tồn khả dụng = tổng tồn − số đang giữ (HOLD_QTY); xuất không được vượt phần này.
        BigDecimal available = balance.subtract(nz(inv.getHoldQty()));
        if (!inbound && available.compareTo(total) < 0) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.overStock",
                    total.stripTrailingZeros().toPlainString(), available.stripTrailingZeros().toPlainString()));
        }

        List<StockMovementDetail> details = new ArrayList<>();
        for (StockLedgerPostRequest.Line line : req.getLines()) {
            StockInventoryDetail lot = inbound ? createLot(req, inv, line, createdBy, createdAt)
                    : takeFromLot(req, inv, line, now);
            details.add(StockMovementDetail.builder().stockInventoryDetailId(lot.getStockInventoryDetailId())
                    .serialNo(line.getSerialNo() != null ? line.getSerialNo() : lot.getSerialNo())
                    .qty(inbound ? line.getQty() : line.getQty().negate())
                    .unitPrice(line.getUnitPrice() != null ? line.getUnitPrice() : lot.getUnitPrice())
                    .createdBy(createdBy).createdAt(createdAt).build());
        }

        balance = balance.add(signed);
        inv.setTotalQty(balance);
        inv.setUpdatedBy(req.getUser());
        inv.setUpdatedAt(now);
        inventoryRepository.save(inv);

        StockMovement mv = movementRepository.save(fill(existing, req, inv, signed, balance, now));
        details.forEach(d -> d.setMovementId(mv.getMovementId()));
        movementDetailRepository.saveAll(details);
        log.info("Ghi sổ kho thành công: movementId={}, tồn sau={}", mv.getMovementId(), balance);
        return mv;
    }

    @Override
    @Transactional
    public StockMovement adjust(StockLedgerPostRequest req) {
        validate(req);
        if (!StockLedgerService.isInbound(req.getMovementType()) || req.getMovementId() == null
                || req.getLines().size() != 1) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.adjust.unsupported"));
        }
        StockMovement mv = findApproved(req.getMovementId(), "stockLedger.reverse.onlyApproved");
        // Khóa dòng tồn là lần chạm đầu tiên, trước khi đọc lô/chi tiết.
        StockInventory inv = inventoryRepository.lockById(mv.getStockInventoryId()).orElseThrow(() -> new NotFoundException(
                msgWithId("stockLedger.inventory.notFound", mv.getStockInventoryId())));
        List<StockMovementDetail> details = movementDetailRepository.findByMovementId(mv.getMovementId());
        boolean sameTarget = Objects.equals(mv.getWarehouseId(), req.getWarehouseId())
                && Objects.equals(mv.getGoodsId(), req.getGoodsId());
        if (!sameTarget || details.size() != 1) {
            doReverse(mv.getMovementId(), req.getUser());
            return doPost(req);
        }
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        StockMovementDetail detail = details.get(0);
        StockInventoryDetail lot = inventoryDetailRepository.findById(detail.getStockInventoryDetailId())
                .orElseThrow(() -> new NotFoundException(msgWithId(LOT_NOT_FOUND, detail.getStockInventoryDetailId())));
        StockLedgerPostRequest.Line line = req.getLines().get(0);
        BigDecimal delta = line.getQty().subtract(detail.getQty());
        BigDecimal lotQty = nz(lot.getQty()).add(delta);
        BigDecimal total = nz(inv.getTotalQty()).add(delta);
        if (lotQty.signum() < 0 || total.signum() < 0) {
            BigDecimal exported = detail.getQty().subtract(nz(lot.getQty()));
            throw new BadRequestException(messageHelper.getMessage("stockLedger.adjust.belowExported",
                    exported.stripTrailingZeros().toPlainString()));
        }
        lot.setQty(lotQty);
        lot.setUnitPrice(line.getUnitPrice());
        touch(lot, req.getUser(), now);
        inventoryDetailRepository.save(lot);
        detail.setQty(line.getQty());
        detail.setUnitPrice(line.getUnitPrice());
        movementDetailRepository.save(detail);
        inv.setTotalQty(total);
        inv.setUpdatedBy(req.getUser());
        inv.setUpdatedAt(now);
        inventoryRepository.save(inv);
        StockMovement saved = movementRepository.save(
                fill(mv, req, inv, line.getQty(), total, now));
        log.info("Điều chỉnh tại chỗ phiếu {}: chênh lệch số lượng {}, tồn sau {}", saved.getMovementId(), delta, total);
        return saved;
    }

    @Override
    @Transactional
    public void lockInventories(Collection<Long> inventoryIds) {
        inventoryIds.stream().filter(Objects::nonNull).distinct().sorted()
                .forEach(inventoryRepository::lockById);
    }

    @Override
    @Transactional
    public StockMovement cancel(Long movementId, String user) {
        StockMovement mv = findApproved(movementId, "stockLedger.cancel.onlyApproved");
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        undoEffect(mv, movementDetailRepository.findByMovementId(movementId), user, now);
        mv.setMovementStatus(STATUS_CANCELLED);
        mv.setBalanceAfter(null);
        mv.setUpdatedBy(user);
        mv.setUpdatedAt(now);
        return movementRepository.save(mv);
    }

    @Override
    @Transactional
    public void reverse(Long movementId, String user) {
        doReverse(movementId, user);
    }

    /** Thân của {@link #reverse}: {@code adjust}/{@code delete} gọi thẳng để cùng một giao dịch. */
    private void doReverse(Long movementId, String user) {
        StockMovement mv = findApproved(movementId, "stockLedger.reverse.onlyApproved");
        LocalDateTime now = LocalDateTime.now(ZoneIdConstants.ASIA_HO_CHI_MINH);
        List<StockMovementDetail> details = movementDetailRepository.findByMovementId(movementId);
        List<StockInventoryDetail> lots = undoEffect(mv, details, user, now);
        movementDetailRepository.deleteAll(details);
        movementDetailRepository.flush();
        // Lô do phiếu nhập tạo: hết hàng và không còn dòng chi tiết nào khác trỏ tới thì xóa theo.
        for (StockInventoryDetail lot : lots) {
            boolean empty = nz(lot.getQty()).signum() == 0;
            if (empty && !movementDetailRepository.existsByStockInventoryDetailId(lot.getStockInventoryDetailId())) {
                inventoryDetailRepository.delete(lot);
            }
        }
        log.info("Hoàn tác phiếu {} ({} dòng chi tiết) bởi {}", movementId, details.size(), user);
    }

    @Override
    @Transactional
    public void delete(Long movementId, String user) {
        doReverse(movementId, user);
        movementRepository.deleteById(movementId);
        log.info("Xóa cứng phiếu sổ kho {} bởi {}", movementId, user);
    }

    /** Cộng/trừ ngược số lượng của từng dòng vào lô và tổng tồn; trả các lô đã chạm tới. */
    private List<StockInventoryDetail> undoEffect(StockMovement mv, List<StockMovementDetail> details, String user,
                                                  LocalDateTime now) {
        StockInventory inv = inventoryRepository.lockById(mv.getStockInventoryId())
                .orElseThrow(() -> new NotFoundException(
                        msgWithId("stockLedger.inventory.notFound", mv.getStockInventoryId())));
        List<StockInventoryDetail> touched = new ArrayList<>();
        for (StockMovementDetail d : details) {
            StockInventoryDetail lot = inventoryDetailRepository.findById(d.getStockInventoryDetailId())
                    .orElseThrow(() -> new NotFoundException(
                            msgWithId(LOT_NOT_FOUND, d.getStockInventoryDetailId())));
            BigDecimal qty = nz(lot.getQty()).subtract(d.getQty());
            if (qty.signum() < 0) {
                throw new BadRequestException(msgWithId("stockLedger.reverse.lotExported", lot.getStockInventoryDetailId()));
            }
            lot.setQty(qty);
            touch(lot, user, now);
            touched.add(inventoryDetailRepository.save(lot));
        }
        BigDecimal total = nz(inv.getTotalQty()).subtract(mv.getTotalQty());
        if (total.signum() < 0) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.reverse.negativeStock"));
        }
        inv.setTotalQty(total);
        inv.setUpdatedBy(user);
        inv.setUpdatedAt(now);
        inventoryRepository.save(inv);
        return touched;
    }

    private StockInventoryDetail createLot(StockLedgerPostRequest req, StockInventory inv,
                                           StockLedgerPostRequest.Line line, String createdBy, LocalDateTime createdAt) {
        return inventoryDetailRepository.save(StockInventoryDetail.builder()
                .stockInventoryId(inv.getStockInventoryId())
                .serialNo(line.getSerialNo()).qty(line.getQty()).unitPrice(line.getUnitPrice())
                .qualityGrade(req.getQualityGrade()).createdBy(createdBy).createdAt(createdAt).build());
    }

    private StockInventoryDetail takeFromLot(StockLedgerPostRequest req, StockInventory inv,
                                             StockLedgerPostRequest.Line line, LocalDateTime now) {
        StockInventoryDetail lot = findLot(line, inv);
        if (nz(lot.getQty()).compareTo(line.getQty()) < 0) {
            throw new BadRequestException(msgWithId("stockLedger.lot.insufficient", lot.getStockInventoryDetailId()));
        }
        lot.setQty(lot.getQty().subtract(line.getQty()));
        touch(lot, req.getUser(), now);
        return inventoryDetailRepository.save(lot);
    }

    /** Dòng mới, hoặc dòng cũ được ghi lại (giữ MOVEMENT_ID, CREATED_AT, CREATED_BY). */
    private StockMovement fill(StockMovement existing, StockLedgerPostRequest req, StockInventory inv,
                               BigDecimal signed, BigDecimal balance, LocalDateTime now) {
        StockMovement mv = existing != null ? existing
                : StockMovement.builder().createdBy(req.getUser()).createdAt(now).build();
        mv.setStockInventoryId(inv.getStockInventoryId());
        mv.setMovementType(req.getMovementType());
        mv.setTotalQty(signed);
        mv.setBalanceAfter(balance);
        mv.setWarehouseId(req.getWarehouseId());
        mv.setGoodsId(req.getGoodsId());
        mv.setQualityGrade(req.getQualityGrade());
        mv.setMethod(req.getMethod());
        mv.setVoucherId(req.getVoucherId());
        mv.setOrderId(req.getOrderId());
        mv.setDecisionId(req.getDecisionId());
        mv.setApprovedAt(now);
        mv.setMovementDate(req.getMovementDate() != null ? req.getMovementDate() : now);
        mv.setDescription(req.getDescription());
        mv.setMovementStatus(STATUS_APPROVED);
        // Người/Ngày cập nhật ghi ở MỌI lần lưu, kể cả lần đầu (md Bo_nganh).
        mv.setUpdatedBy(req.getUser());
        mv.setUpdatedAt(now);
        return mv;
    }

    private StockMovement findMovement(Long movementId) {
        return movementRepository.findById(movementId).orElseThrow(() -> new NotFoundException(
                msgWithId("stockLedger.movement.notFound", movementId)));
    }

    private StockMovement findApproved(Long movementId, String notApprovedKey) {
        StockMovement mv = findMovement(movementId);
        if (!STATUS_APPROVED.equals(mv.getMovementStatus())) {
            throw new BadRequestException(messageHelper.getMessage(notApprovedKey));
        }
        return mv;
    }

    private StockInventory lockOrCreate(StockLedgerPostRequest req, boolean inbound, LocalDateTime now) {
        return inventoryRepository.lockByWarehouseIdAndGoodsId(req.getWarehouseId(), req.getGoodsId())
                .orElseGet(() -> {
                    if (!inbound) {
                        throw new BadRequestException(messageHelper.getMessage("stockLedger.noStock"));
                    }
                    return inventoryRepository.save(StockInventory.builder().warehouseId(req.getWarehouseId())
                            .goodsId(req.getGoodsId()).totalQty(BigDecimal.ZERO).holdQty(BigDecimal.ZERO)
                            .createdBy(req.getUser()).createdAt(now).build());
                });
    }

    private StockInventoryDetail findLot(StockLedgerPostRequest.Line line, StockInventory inv) {
        if (line.getStockInventoryDetailId() == null) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.lot.required"));
        }
        StockInventoryDetail lot = inventoryDetailRepository.findById(line.getStockInventoryDetailId())
                .orElseThrow(() -> new NotFoundException(
                        msgWithId(LOT_NOT_FOUND, line.getStockInventoryDetailId())));
        if (!inv.getStockInventoryId().equals(lot.getStockInventoryId())) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.lot.mismatch"));
        }
        return lot;
    }

    private void validate(StockLedgerPostRequest req) {
        boolean knownType = req != null && (StockLedgerService.isInbound(req.getMovementType())
                || EXPORT.equals(req.getMovementType()));
        if (!knownType) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.type.invalid"));
        }
        if (req.getWarehouseId() == null || req.getGoodsId() == null) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.target.missing"));
        }
        if (req.getLines() == null || req.getLines().isEmpty()) {
            throw new BadRequestException(messageHelper.getMessage("stockLedger.lines.empty"));
        }
        for (StockLedgerPostRequest.Line l : req.getLines()) {
            if (l.getQty() == null || l.getQty().signum() <= 0) {
                throw new BadRequestException(messageHelper.getMessage("stockLedger.qty.positive"));
            }
        }
    }

    /** Thông báo cho người dùng KHÔNG kèm id nội bộ; id chỉ ghi log để truy vết. */
    private String msgWithId(String key, Object id) {
        log.warn("Sổ kho: {} (id={})", key, id);
        return messageHelper.getMessage(key);
    }

    private static void touch(StockInventoryDetail lot, String user, LocalDateTime now) {
        lot.setUpdatedBy(user);
        lot.setUpdatedAt(now);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
