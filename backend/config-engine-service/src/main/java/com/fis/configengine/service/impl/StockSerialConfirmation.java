package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Bước chốt serial của hàng quản lý theo serial (xuat-hang-theo-serial.md §Quy tắc tồn kho): lập Phiếu xuất kho chưa trừ,
 * chỉ tạm giữ; chứng từ serial chốt (trừ tồn) theo mốc {@code STOCK_POST_ON} của nó — {@link StockPostingServiceImpl}
 * (28/10/2026: khi Đã duyệt). BR2 tổng serial = số lượng trên phiếu; BR6 sửa thì cập nhật lại tồn.
 *
 * <p>Chứng từ chốt (XHTT) trỏ về phiếu xuất qua {@code VOUCHER_NO}. Các dòng HOLD của phiếu xuất được chốt sang
 * APPROVED tại chỗ (giữ {@code VOUCHER_ID} = phiếu xuất — sổ kho ghi theo phiếu), gắn từng serial vào dòng con.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockSerialConfirmation {

    private static final String EXPORT = "EXPORT";
    private static final String HOLD = "HOLD";
    private static final String APPROVED = "APPROVED";
    private static final String OUT_FOR_SERVICE = "OUT_FOR_SERVICE";

    private final StockPostingRepository repository;
    private final StockPostingWriter writer;
    private final MessageHelper messageHelper;
    private final ExportServiceMethods serviceMethods;

    /** Phiếu xuất mà chứng từ này chốt serial cho ({@code VOUCHER_NO}) — rỗng nếu không trỏ phiếu nào. */
    Optional<Long> targetVoucher(DocHeader doc) {
        if (doc.getVoucherNo() == null || doc.getVoucherNo().isBlank()) {
            return Optional.empty();
        }
        return repository.voucherIdByDocNo(doc.getVoucherNo().trim(), doc.getDocHeaderId());
    }

    /**
     * Chốt (hoặc chốt lại) serial cho phiếu xuất {@code voucherId}. Dòng đã chốt mà danh sách serial đổi thì trả về
     * HOLD rồi chốt theo danh sách mới; danh sách không đổi thì không ghi gì.
     */
    void confirm(DocHeader doc, Long voucherId, String method, String user) {
        List<String> serials = repository.serialGridValues(doc.getDocHeaderId());
        List<Movement> rows = repository.movementsOfVoucher(voucherId).stream()
                .filter(m -> EXPORT.equals(m.type()))
                .filter(m -> HOLD.equals(m.status()) || confirmedBySerial(m))
                .toList();
        if (rows.isEmpty()) {
            // Phiếu xuất duyệt trước khi có ghi sổ kho (14/10) — chưa có dòng giữ để chốt; không tự trừ khối lượng.
            log.warn("Phiếu xuất id={} không có dòng giữ hàng để chốt serial (chứng từ id={})", voucherId,
                    doc.getDocHeaderId());
            return;
        }
        if (sameSerials(rows, serials)) {
            return;
        }
        String voucherNo = doc.getVoucherNo().trim();
        rows.stream().filter(m -> APPROVED.equals(m.status())).forEach(m -> writer.reopen(m, voucherNo, user));
        Map<Long, List<Long>> detailsByMovement = assign(rows, serials);
        for (Movement hold : rows) {
            List<Long> detailIds = detailsByMovement.getOrDefault(hold.id(), List.of());
            BigDecimal qty = hold.totalQty().abs();
            if (qty.compareTo(BigDecimal.valueOf(detailIds.size())) != 0) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.countMismatch",
                        voucherNo, qty.stripTrailingZeros().toPlainString(), detailIds.size()));
            }
            approve(hold, detailIds, voucherNo, method, repository.voucherUnitPrice(voucherId, hold.inventoryId()), user);
        }
        log.info("Chốt serial xong: chứng từ id={}, phiếu xuất id={}, {} serial", doc.getDocHeaderId(), voucherId,
                serials.size());
    }

    /**
     * BR2 (gửi duyệt): số serial trên chứng từ phải đúng bằng số lượng phiếu xuất đang giữ. Phiếu chưa có dòng giữ hàng (dữ
     * liệu trước 14/10) thì không kiểm — như {@link #confirm}.
     */
    void requireComplete(DocHeader doc, Long voucherId) {
        List<Movement> rows = repository.movementsOfVoucher(voucherId).stream()
                .filter(m -> EXPORT.equals(m.type()))
                .filter(m -> HOLD.equals(m.status()) || confirmedBySerial(m))
                .toList();
        if (rows.isEmpty()) {
            return;
        }
        BigDecimal need = rows.stream().map(m -> m.totalQty().abs()).reduce(BigDecimal.ZERO, BigDecimal::add);
        int count = repository.serialGridValues(doc.getDocHeaderId()).size();
        if (need.compareTo(BigDecimal.valueOf(count)) != 0) {
            throw new ValidationException(messageHelper.getMessage("stock.serial.countMismatch",
                    doc.getVoucherNo().trim(), need.stripTrailingZeros().toPlainString(), count));
        }
    }

    /**
     * Trả serial đã chốt lại tồn kho (xuat-hang-theo-serial.md §2.4: Từ chối · Hủy văn bản · Xóa — "serial trả lại tồn
     * kho"): các dòng đã chốt của phiếu xuất quay về HOLD, phiếu xuất vẫn giữ hàng như trước khi chốt.
     */
    void release(DocHeader doc, Long voucherId, String user) {
        String voucherNo = doc.getVoucherNo().trim();
        repository.movementsOfVoucher(voucherId).stream()
                .filter(m -> EXPORT.equals(m.type()) && confirmedBySerial(m))
                .forEach(m -> writer.reopen(m, voucherNo, user));
        log.info("Trả serial lại tồn: chứng từ id={}, phiếu xuất id={}", doc.getDocHeaderId(), voucherId);
    }

    /** Dòng đã chốt bằng serial (đã APPROVED và có dòng con serial) — chỉ những dòng này được chốt lại. */
    private boolean confirmedBySerial(Movement m) {
        return APPROVED.equals(m.status())
                && repository.movementDetails(m.id()).stream().anyMatch(d -> d.serialNo() != null);
    }

    private boolean sameSerials(List<Movement> rows, List<String> serials) {
        if (rows.stream().anyMatch(m -> HOLD.equals(m.status()))) {
            return false;
        }
        List<String> current = new ArrayList<>();
        rows.forEach(m -> repository.movementDetails(m.id()).stream().map(MovementDetail::serialNo).forEach(current::add));
        return current.stream().sorted().toList().equals(serials.stream().sorted().toList());
    }

    /** Mỗi serial phải nằm ở đúng một dòng tồn mà phiếu đang giữ, còn trong kho và không bị phiếu khác giữ. */
    private Map<Long, List<Long>> assign(List<Movement> holds, List<String> serials) {
        Map<Long, List<Long>> result = new LinkedHashMap<>();
        for (String serial : serials) {
            Movement owner = null;
            Long detailId = null;
            for (Movement hold : holds) {
                Optional<Detail> detail = repository.serialDetail(hold.inventoryId(), serial, true)
                        .filter(d -> !OUT_FOR_SERVICE.equals(d.condition()));
                if (detail.isPresent()) {
                    owner = hold;
                    detailId = detail.get().id();
                    break;
                }
            }
            if (owner == null) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.notAvailable", serial));
            }
            result.computeIfAbsent(owner.id(), k -> new ArrayList<>()).add(detailId);
        }
        return result;
    }

    private void approve(Movement hold, List<Long> detailIds, String voucherNo, String method, BigDecimal unitPrice,
                         String user) {
        Inventory inv = repository.lockInventory(hold.inventoryId());
        BigDecimal qty = hold.totalQty().abs();
        for (Long detailId : detailIds) {
            String serial = repository.detailById(detailId).map(Detail::serialNo).orElse(null);
            repository.insertMovementDetail(hold.id(), detailId, serial, BigDecimal.ONE.negate(), unitPrice, user);
        }
        BigDecimal total = inv.totalQty().subtract(qty);
        repository.approveMovement(hold.id(), total, LocalDateTime.now(ZoneId.systemDefault()),
                LocalDate.now(ZoneId.systemDefault()), user);
        writer.dispatchSerials(hold.id(), serviceMethods.isService(method), voucherNo, user);
        repository.saveQuantities(inv.id(), total, inv.holdQty().subtract(qty).max(BigDecimal.ZERO), user);
    }
}
