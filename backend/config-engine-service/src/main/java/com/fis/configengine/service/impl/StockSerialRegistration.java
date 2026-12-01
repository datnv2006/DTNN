package com.fis.configengine.service.impl;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.repository.StockPostingRepository.Detail;
import com.fis.configengine.repository.StockPostingRepository.Movement;
import com.fis.configengine.repository.StockPostingRepository.MovementDetail;
import com.fis.configengine.repository.StockPostingRepository.SerialRow;
import com.fis.configengine.repository.StockPostingRepository.Warranty;
import com.fis.core.helper.MessageHelper;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Bước gắn serial cho phiếu NHẬP — đối xứng {@link StockSerialConfirmation} bên xuất. Chứng từ "Nhập hàng vào kho
 * (theo serial)" (NHVK, không tác động kho) trỏ về Phiếu nhập kho đã ghi sổ qua {@code VOUCHER_NO}; cấu hình mô tả:
 * <i>"Ghi nhận danh sách serial vật tư thực nhập vào kho theo Phiếu nhập kho … hoàn thành khi số dòng serial bằng Số
 * lượng thực nhập của phiếu"</i>. Ngày bảo hành ở lưới SERIAL là nguồn của màn Bảo hành VTTB (bao-hanh-vt-tb.md: Thời
 * hạn BH / Ngày bắt đầu BH lấy "lúc Nhập hàng vào kho" theo Tên hàng).
 *
 * <p>Serial chia cho các dòng nhập của phiếu theo thứ tự dòng (NHVK không có cột mặt hàng). Serial quản lý ở
 * {@code STOCK_INVENTORY_DETAIL} (hanx 26/10): dòng lô của lần nhập tách thành từng dòng serial mang ngày bảo hành riêng;
 * từ đó phiếu xuất của mặt hàng này chỉ giữ hàng, trừ tồn ở Xuất hàng theo serial. Xoá chứng từ thì gộp lại về lô
 * ({@link #release}).</p>
 *
 * <p>Kiểu quản lý serial ({@code SERIAL_TYPE}, nhap-hang-vao-kho.md): <b>1 — theo lô</b> đọc lưới {@value #LOT_GRID}, mỗi
 * serial lô mang "Số lượng trong lô" ({@value #LOT_QTY}), tổng các lô = Số lượng thực nhập; lô dài hơn phần còn lại của
 * một dòng nhập thì tách sang dòng nhập kế tiếp cùng số serial. <b>2 — theo thiết bị</b> và <b>3 — thiết bị + bộ phận</b>
 * đọc lưới {@value #DEVICE_GRID}, mỗi serial 1 đơn vị; serial bộ phận (kiểu 3) là chi tiết trong thiết bị, không ghi
 * tồn và không tính vào số lượng.</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StockSerialRegistration {

    private static final String IMPORT = "IMPORT";
    private static final String APPROVED = "APPROVED";
    private static final String OUT_FOR_SERVICE = "OUT_FOR_SERVICE";
    static final String TYPE_FIELD = "SERIAL_TYPE";
    static final String LOT_TYPE = "1";
    static final String DEVICE_GRID = "SERIAL";
    static final String LOT_GRID = "SERIAL_LOT";
    static final String LOT_QTY = "LOT_QTY";

    private final StockPostingRepository repository;
    private final MessageHelper messageHelper;

    /** Tìm chứng từ serial của phiếu và trạng thái nhập serial; null khi dựng tay trong test (bỏ gắn lúc duyệt phiếu). */
    private DocSerialProgress serialProgress;

    @Autowired(required = false)
    void setSerialProgress(DocSerialProgress serialProgress) {
        this.serialProgress = serialProgress;
    }

    /** Phiếu nhập đã ghi sổ mà chứng từ này gắn serial cho — rỗng nếu loại chứng từ không có lưới SERIAL. */
    Optional<Long> targetImport(DocHeader doc) {
        if (doc.getVoucherNo() == null || doc.getVoucherNo().isBlank() || !repository.hasSerialGrid(doc.getDocTypeCode())) {
            return Optional.empty();
        }
        return repository.voucherIdByDocNo(doc.getVoucherNo().trim(), doc.getDocHeaderId())
                .filter(id -> !importRows(id).isEmpty());
    }

    /** Gắn (hoặc gắn lại khi sửa) lưới SERIAL của chứng từ vào các dòng nhập của phiếu {@code voucherId}. */
    void register(DocHeader doc, Long voucherId, String user) {
        String voucherNo = doc.getVoucherNo().trim();
        boolean byLot = LOT_TYPE.equals(repository.docAttr(doc.getDocHeaderId(), TYPE_FIELD));
        List<SerialRow> rows = byLot
                ? repository.serialGridRows(doc.getDocHeaderId(), LOT_GRID, LOT_QTY)
                : repository.serialGridRows(doc.getDocHeaderId());
        requireDistinct(rows);
        List<Movement> imports = importRows(voucherId);
        BigDecimal total = imports.stream().map(Movement::totalQty).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal entered = rows.stream().map(SerialRow::qty).reduce(BigDecimal.ZERO, BigDecimal::add);
        boolean badLotQty = rows.stream().anyMatch(r -> r.qty().signum() <= 0);
        boolean fractionalUnits = !byLot && imports.stream().anyMatch(m -> m.totalQty().stripTrailingZeros().scale() > 0);
        if (entered.compareTo(total) < 0 && !badLotQty) {
            // Lưu dở (vòng 8 Q17): chưa đủ serial thì chưa gắn vào tồn; danh sách đã gắn trước đó (bớt serial) trả về lô
            release(doc, voucherId, user);
            log.info("Serial chưa đủ ({} / {}): chưa gắn vào tồn — chứng từ id={}", entered, total, doc.getDocHeaderId());
            return;
        }
        if (total.compareTo(entered) != 0 || badLotQty || fractionalUnits) {
            throw new ValidationException(messageHelper.getMessage("stock.serial.importCountMismatch", voucherNo,
                    total.stripTrailingZeros().toPlainString(), entered.stripTrailingZeros().toPlainString()));
        }
        List<List<SerialRow>> parts = allocate(rows, imports);
        for (int i = 0; i < imports.size(); i++) {
            splitIntoSerials(imports.get(i), parts.get(i), voucherId, voucherNo, user);
        }
        log.info("Gắn serial nhập kho xong: chứng từ id={}, phiếu nhập id={}, {} serial ({})", doc.getDocHeaderId(),
                voucherId, rows.size(), byLot ? "theo lô" : "theo thiết bị");
    }

    /**
     * Chia serial cho các dòng nhập theo thứ tự: mỗi dòng nhập nhận đúng số lượng của nó. Serial lô vượt phần còn lại của
     * dòng nhập thì tách thành 2 mảnh cùng số serial (mảnh sau sang dòng nhập kế tiếp). Tổng đã khớp trước khi gọi.
     */
    static List<List<SerialRow>> allocate(List<SerialRow> rows, List<Movement> imports) {
        List<List<SerialRow>> parts = new ArrayList<>();
        int idx = 0;
        BigDecimal left = rows.isEmpty() ? BigDecimal.ZERO : rows.getFirst().qty();
        for (Movement m : imports) {
            List<SerialRow> part = new ArrayList<>();
            BigDecimal need = m.totalQty();
            while (need.signum() > 0 && idx < rows.size()) {
                SerialRow r = rows.get(idx);
                BigDecimal take = left.min(need);
                part.add(new SerialRow(r.serialNo(), r.warranty(), take));
                need = need.subtract(take);
                left = left.subtract(take);
                if (left.signum() <= 0) {
                    idx++;
                    left = idx < rows.size() ? rows.get(idx).qty() : BigDecimal.ZERO;
                }
            }
            parts.add(part);
        }
        return parts;
    }

    /**
     * Phiếu nhập vừa Đã duyệt (ghi sổ xong): gắn serial của các chứng từ serial ĐỦ số lượng trỏ về phiếu — serial nhập từ khi
     * phiếu còn Dự thảo (BA chốt vòng 8 Q18); chứng từ còn Đang nhập chưa gắn.
     */
    void registerForVoucher(DocHeader voucher, String user) {
        if (serialProgress == null || voucher == null || voucher.getDocHeaderId() == null
                || importRows(voucher.getDocHeaderId()).isEmpty()) {
            return;
        }
        for (DocHeader doc : serialProgress.docsOfVoucher(voucher)) {
            if (repository.hasSerialGrid(doc.getDocTypeCode())
                    && DocSerialProgress.COMPLETED.equals(serialProgress.statusOf(doc))) {
                register(doc, voucher.getDocHeaderId(), user);
            }
        }
    }

    /** Xoá chứng từ gắn serial: serial của các dòng nhập gộp lại về một dòng lô như lúc phiếu nhập vừa ghi sổ. */
    void release(DocHeader doc, Long voucherId, String user) {
        String voucherNo = doc.getVoucherNo().trim();
        for (Movement m : importRows(voucherId)) {
            List<MovementDetail> current = repository.movementDetails(m.id());
            if (!current.isEmpty() && current.stream().allMatch(d -> d.serialNo() != null)) {
                backToLot(m, current, repository.voucherUnitPrice(voucherId, m.inventoryId()), voucherNo, user);
            }
        }
        log.info("Hoàn serial nhập kho: chứng từ id={}, phiếu nhập id={}", doc.getDocHeaderId(), voucherId);
    }

    private List<Movement> importRows(Long voucherId) {
        return repository.movementsOfVoucher(voucherId).stream()
                .filter(m -> IMPORT.equals(m.type()) && APPROVED.equals(m.status()))
                .toList();
    }

    private void requireDistinct(List<SerialRow> rows) {
        Set<String> seen = new HashSet<>();
        for (SerialRow r : rows) {
            if (!seen.add(r.serialNo())) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.duplicateInList", r.serialNo()));
            }
        }
    }

    private void splitIntoSerials(Movement m, List<SerialRow> part, Long voucherId, String voucherNo, String user) {
        List<MovementDetail> current = repository.movementDetails(m.id());
        boolean registered = !current.isEmpty() && current.stream().allMatch(d -> d.serialNo() != null);
        Set<String> wanted = new HashSet<>(part.stream().map(r -> pieceKey(r.serialNo(), r.qty())).toList());
        if (registered && wanted.equals(new HashSet<>(current.stream()
                .map(d -> pieceKey(d.serialNo(), d.qty())).toList()))) {
            // Cùng danh sách serial: chỉ cập nhật ngày bảo hành
            Map<String, Long> ids = new HashMap<>();
            current.forEach(d -> ids.put(d.serialNo(), d.detailId()));
            part.forEach(r -> repository.updateWarranty(ids.get(r.serialNo()), r.warranty(), user));
            return;
        }
        BigDecimal price = repository.voucherUnitPrice(voucherId, m.inventoryId());
        if (registered) {
            backToLot(m, current, price, voucherNo, user);
            current = repository.movementDetails(m.id());
        }
        Detail lot = current.size() == 1 && current.getFirst().serialNo() == null
                ? repository.detailById(current.getFirst().detailId())
                        .filter(d -> d.qty().compareTo(m.totalQty()) == 0).orElse(null)
                : null;
        if (lot == null) {
            throw new ValidationException(messageHelper.getMessage("stock.serial.lotUsed", voucherNo));
        }
        for (SerialRow r : part) {
            if (repository.serialDetail(m.inventoryId(), r.serialNo(), false).isPresent()) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.duplicate", r.serialNo()));
            }
        }
        // Tích lượng kho sử dụng của lô (phiếu nhập vật tư) chia lại theo SL cho các serial — tổng giữ nguyên
        List<BigDecimal> areas = StockUsedArea.split(StockUsedArea.sum(current),
                part.stream().map(SerialRow::qty).toList());
        repository.deleteMovementDetails(m.id());
        repository.deleteDetail(lot.id());
        for (int i = 0; i < part.size(); i++) {
            SerialRow r = part.get(i);
            Long detailId = repository.insertDetail(new StockPostingRepository.NewDetail(m.inventoryId(), r.serialNo(),
                    r.qty(), price, voucherNo, r.warranty(), areas.get(i)), user);
            repository.insertMovementDetail(m.id(), new MovementDetail(detailId, r.serialNo(), r.qty(), areas.get(i)),
                    price, user);
        }
    }

    /** Khoá so sánh "danh sách serial không đổi": serial + số lượng (serial lô đổi số lượng là đổi danh sách). */
    private static String pieceKey(String serialNo, BigDecimal qty) {
        return serialNo + "|" + (qty == null ? "1" : qty.stripTrailingZeros().toPlainString());
    }

    /** Sửa danh sách serial: gộp các serial đã gắn về một dòng lô — chỉ khi serial nào cũng còn nguyên trong kho. */
    private void backToLot(Movement m, List<MovementDetail> current, BigDecimal price, String voucherNo, String user) {
        for (MovementDetail d : current) {
            boolean untouched = repository.serialDetail(m.inventoryId(), d.serialNo(), true)
                    .filter(x -> x.id().equals(d.detailId()) && !OUT_FOR_SERVICE.equals(x.condition()))
                    .isPresent() && !repository.detailUsedElsewhere(d.detailId(), m.id());
            if (!untouched) {
                throw new ValidationException(messageHelper.getMessage("stock.serial.registeredMoved", d.serialNo()));
            }
        }
        BigDecimal area = StockUsedArea.sum(current);
        repository.deleteMovementDetails(m.id());
        current.forEach(d -> repository.deleteDetail(d.detailId()));
        Long lotId = repository.insertDetail(new StockPostingRepository.NewDetail(m.inventoryId(), null, m.totalQty(),
                price, voucherNo, Warranty.NONE, area), user);
        repository.insertMovementDetail(m.id(), new MovementDetail(lotId, null, m.totalQty(), area), price, user);
    }
}
