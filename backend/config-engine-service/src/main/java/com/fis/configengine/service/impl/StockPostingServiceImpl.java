package com.fis.configengine.service.impl;

import com.fis.configengine.constants.AppConstants;
import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.DocType;
import com.fis.configengine.repository.DocTypeRepository;
import com.fis.configengine.repository.StockPostingRepository;
import com.fis.configengine.repository.StockPostingRepository.Inventory;
import com.fis.configengine.repository.StockPostingRepository.Movement;
import com.fis.configengine.repository.StockPostingRepository.NewMovement;
import com.fis.configengine.service.StockPostingService;
import com.fis.core.helper.MessageHelper;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.validation.ValidationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Ghi sổ kho theo cấu hình chứng từ (hanx chốt 14/10). Vòng đời một dòng {@code STOCK_MOVEMENT}:
 *
 * <pre>
 * Gửi duyệt phiếu OUT  → INSERT EXPORT, MOVEMENT_STATUS=HOLD, HOLD_QTY += N      (giữ, chưa trừ tồn)
 * Duyệt (APPROVED)     → HOLD → APPROVED, TOTAL_QTY −= N, HOLD_QTY −= N            (phiếu IN: INSERT APPROVED, TOTAL_QTY += N)
 * Từ chối / Hủy        → HOLD → CANCEL (HOLD_QTY −= N); APPROVED → CANCEL + hoàn kho
 * </pre>
 *
 * <p>Mốc ghi sổ theo {@code DOC_TYPE.STOCK_POST_ON}: {@code CREATED} ghi luôn lúc gửi duyệt (không qua giữ); còn lại
 * ({@code APPROVED}, {@code CONFIRMED} — chưa có bước xác nhận riêng) ghi lúc duyệt. {@code STOCK_EFFECT} TRANSFER /
 * ADJUST chưa ghi sổ: lưới chưa có khoá kho đi/kho đến và SL chênh lệch — chỉ log cảnh báo.</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StockPostingServiceImpl implements StockPostingService {

    static final String IN = "IN";
    static final String OUT = "OUT";
    private static final String HOLD = "HOLD";
    private static final String APPROVED = "APPROVED";
    private static final String OUT_FOR_SERVICE = "OUT_FOR_SERVICE";
    private static final List<String> MOVEMENT_DATE_KEYS = List.of("RECEIVE_DATE", "ISSUE_DATE", "DOC_DATE");

    private final DocTypeRepository docTypeRepository;
    private final StockPostingRepository repository;
    private final StockPostingWriter writer;
    private final StockSerialConfirmation serialConfirmation;
    private final StockSerialRegistration serialRegistration;
    /** Hình thức xuất đi rồi về: serial giữ dòng chi tiết, chỉ đổi tình trạng (AP_DOMAIN EXPORT_SERVICE_METHOD). */
    private final ExportServiceMethods serviceMethods;
    private final MessageHelper messageHelper;

    @Override
    public void sync(DocHeader doc) {
        Optional<DocType> type = stockType(doc);
        if (type.isEmpty()) {
            return;
        }
        String effect = effectOf(type.get());
        boolean postOnSubmit = postOnSave(type.get());
        log.info("Bắt đầu ghi sổ kho: id={}, loại={}, tác động={}, trạng thái={}", doc.getDocHeaderId(),
                doc.getDocTypeCode(), effect, doc.getApprovalStatus());
        // Toàn vẹn sổ kho không theo phân quyền dữ liệu của người bấm duyệt.
        DataScopeContext.runUnscoped(() -> {
            Optional<Long> voucher = OUT.equals(effect) ? serialConfirmation.targetVoucher(doc) : Optional.empty();
            if (voucher.isPresent()) {
                syncSerialConfirmation(doc, voucher.get(), postOnSubmit);
                return;
            }
            dispatch(doc, effect, postOnSubmit);
            if (IN.equals(effect) && AppConstants.ApprovalStatus.APPROVED.equals(doc.getApprovalStatus())) {
                // Serial nhập trước khi phiếu Đã duyệt (từ lúc lập phiếu) gắn vào tồn ngay khi phiếu ghi sổ
                serialRegistration.registerForVoucher(doc, user());
            }
        });
    }

    /**
     * Chứng từ chốt serial cho một phiếu xuất (Xuất hàng theo serial). Mốc trừ tồn theo {@code STOCK_POST_ON}:
     * <ul>
     *   <li>{@code CREATED} — trừ lúc LƯU ({@link #onSave}); duyệt không ghi thêm (cấu hình trước 28/10/2026);</li>
     *   <li>khác — Lưu / Gửi duyệt chỉ giữ chỗ serial (phiếu xuất vẫn giữ hàng), trừ tồn khi chứng từ <b>Đã duyệt</b>
     *   (xuat-hang-theo-serial.md §Quy tắc tồn kho, BR6 — 28/10/2026); Gửi duyệt phải đủ số serial (BR2).</li>
     * </ul>
     * Từ chối / Hủy văn bản: trả serial đã chốt về tồn (phiếu xuất giữ hàng lại như trước khi chốt).
     */
    private void syncSerialConfirmation(DocHeader doc, Long voucherId, boolean postOnSave) {
        String status = doc.getApprovalStatus();
        if (AppConstants.ApprovalStatus.REJECTED.equals(status) || AppConstants.ApprovalStatus.CANCELLED.equals(status)) {
            serialConfirmation.release(doc, voucherId, user());
            return;
        }
        if (postOnSave) {
            return;
        }
        if (AppConstants.ApprovalStatus.PENDING.equals(status)) {
            serialConfirmation.requireComplete(doc, voucherId);
        } else if (AppConstants.ApprovalStatus.APPROVED.equals(status)) {
            String method = repository.voucherMethod(voucherId).orElse(doc.getMethod());
            serialConfirmation.confirm(doc, voucherId, method, user());
        }
    }

    @Override
    public boolean postsThroughVoucher(DocHeader doc) {
        Optional<DocType> type = stockType(doc);
        if (type.isEmpty() || !OUT.equals(effectOf(type.get()))) {
            return false;
        }
        return DataScopeContext.runUnscoped(() -> serialConfirmation.targetVoucher(doc).isPresent());
    }

    @Override
    public void onDelete(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null || doc.getDocTypeCode() == null) {
            return;
        }
        Optional<DocType> type = stockType(doc);
        DataScopeContext.runUnscoped(() -> {
            if (type.isEmpty()) {
                serialRegistration.targetImport(doc).ifPresent(v -> serialRegistration.release(doc, v, user()));
            } else if (OUT.equals(effectOf(type.get()))) {
                serialConfirmation.targetVoucher(doc).ifPresent(v -> serialConfirmation.release(doc, v, user()));
            }
        });
    }

    /**
     * {@code STOCK_POST_ON=CREATED} ("Khi lập", cau-hinh-chung-tu.md §4.2): ghi ngay khi lưu, sửa thì ghi lại.
     * Chứng từ xuất trỏ về một phiếu xuất qua {@code VOUCHER_NO} (Xuất hàng theo serial) thì đây là bước CHỐT serial
     * cho phiếu đó — xem {@link StockSerialConfirmation}.
     */
    @Override
    public void onSave(DocHeader doc) {
        Optional<DocType> type = stockType(doc);
        if (type.isEmpty()) {
            registerImportSerials(doc);
            return;
        }
        if (!postOnSave(type.get())) {
            return;
        }
        String status = doc.getApprovalStatus();
        if (AppConstants.ApprovalStatus.REJECTED.equals(status) || AppConstants.ApprovalStatus.CANCELLED.equals(status)) {
            return;
        }
        String effect = effectOf(type.get());
        log.info("Ghi sổ kho lúc lưu: id={}, loại={}, tác động={}", doc.getDocHeaderId(), doc.getDocTypeCode(), effect);
        DataScopeContext.runUnscoped(() -> {
            Optional<Long> voucher = OUT.equals(effect) ? serialConfirmation.targetVoucher(doc) : Optional.empty();
            if (voucher.isPresent()) {
                String method = repository.voucherMethod(voucher.get()).orElse(doc.getMethod());
                serialConfirmation.confirm(doc, voucher.get(), method, user());
                return;
            }
            repost(doc, effect);
        });
    }

    /**
     * Chứng từ không tác động kho nhưng trỏ về một phiếu NHẬP đã ghi sổ qua {@code VOUCHER_NO} và có lưới SERIAL (Nhập
     * hàng vào kho theo serial): lưu là gắn serial + ngày bảo hành vào các dòng nhập — xem {@link StockSerialRegistration}.
     */
    private void registerImportSerials(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null
                || AppConstants.ApprovalStatus.CANCELLED.equals(doc.getApprovalStatus())) {
            return;
        }
        DataScopeContext.runUnscoped(() -> serialRegistration.targetImport(doc)
                .ifPresent(voucherId -> serialRegistration.register(doc, voucherId, user())));
    }

    /** Ghi lại khi dòng hàng đổi: hủy các dòng đã ghi (hoàn kho) rồi ghi theo dòng hàng hiện tại. */
    private void repost(DocHeader doc, String effect) {
        List<Movement> movements = repository.movementsOfVoucher(doc.getDocHeaderId());
        List<Movement> active = movements.stream()
                .filter(m -> HOLD.equals(m.status()) || APPROVED.equals(m.status())).toList();
        List<StockDocLines.Group> groups = StockDocLines.read(repository, doc.getDocHeaderId(), messageHelper);
        if (!active.isEmpty() && unchanged(active, groups)) {
            return;
        }
        active.forEach(m -> writer.cancel(m, doc.getDocNo(), user()));
        post(doc, effect, List.of());
    }

    /** Dòng đã ghi khớp đúng dòng hàng hiện tại (cùng tập kho × hàng × SL)? */
    private boolean unchanged(List<Movement> active, List<StockDocLines.Group> groups) {
        if (active.size() != groups.size()) {
            return false;
        }
        return groups.stream().allMatch(g -> active.stream().anyMatch(m -> APPROVED.equals(m.status()) && matches(m, g)));
    }

    private Optional<DocType> stockType(DocHeader doc) {
        if (doc == null || doc.getDocHeaderId() == null || doc.getDocTypeCode() == null) {
            return Optional.empty();
        }
        Optional<DocType> type = docTypeRepository.findByCodeIgnoreCase(doc.getDocTypeCode());
        String effect = type.map(StockPostingServiceImpl::effectOf).orElse("NONE");
        if ("NONE".equals(effect)) {
            return Optional.empty();
        }
        if (!IN.equals(effect) && !OUT.equals(effect)) {
            // Theo md, điều chuyển = cặp PXK + PNK và chênh lệch kiểm kê = PNK theo QĐ xử lý — không chứng từ nghiệp vụ
            // nào cần TRANSFER/ADJUST (xem StockPostingServiceImpl Javadoc).
            log.warn("Chưa ghi sổ kho cho STOCK_EFFECT={} (chứng từ {} id={})", effect, doc.getDocTypeCode(),
                    doc.getDocHeaderId());
            return Optional.empty();
        }
        return type;
    }

    private static String effectOf(DocType type) {
        return type.getStockEffect() == null ? "NONE" : type.getStockEffect().trim().toUpperCase(Locale.ROOT);
    }

    private static boolean postOnSave(DocType type) {
        return "CREATED".equalsIgnoreCase(type.getStockPostOn());
    }

    private void dispatch(DocHeader doc, String effect, boolean postOnSubmit) {
        List<Movement> movements = repository.movementsOfVoucher(doc.getDocHeaderId());
        boolean posted = movements.stream().anyMatch(m -> APPROVED.equals(m.status()));
        boolean active = posted || movements.stream().anyMatch(m -> HOLD.equals(m.status()));
        String status = doc.getApprovalStatus();
        if (AppConstants.ApprovalStatus.PENDING.equals(status)) {
            if (postOnSubmit && !posted) {
                post(doc, effect, movements);
            } else if (!postOnSubmit && OUT.equals(effect) && !active) {
                hold(doc);
            } else if (!postOnSubmit && IN.equals(effect)) {
                // Phiếu nhập chưa ghi gì lúc gửi duyệt, nhưng kiểm dòng hàng ngay — đừng để chuỗi ký đi hết rồi mới chặn.
                StockDocLines.read(repository, doc.getDocHeaderId(), messageHelper);
            }
        } else if (AppConstants.ApprovalStatus.APPROVED.equals(status)) {
            if (!posted) {
                post(doc, effect, movements);
            }
        } else if (AppConstants.ApprovalStatus.REJECTED.equals(status)
                || AppConstants.ApprovalStatus.CANCELLED.equals(status)) {
            movements.stream().filter(m -> HOLD.equals(m.status()) || APPROVED.equals(m.status()))
                    .forEach(m -> writer.cancel(m, doc.getDocNo(), user()));
        }
    }

    /** Phiếu xuất gửi duyệt: giữ đủ số lượng (và từng serial) ở các dòng tồn, chưa trừ tồn. */
    private void hold(DocHeader doc) {
        for (StockDocLines.Group g : StockDocLines.read(repository, doc.getDocHeaderId(), messageHelper)) {
            holdGroup(doc, g);
        }
        log.info("Giữ hàng xong: phiếu id={}", doc.getDocHeaderId());
    }

    private void holdGroup(DocHeader doc, StockDocLines.Group g) {
        Inventory inv = lockExisting(g);
        requireAvailable(g, inv.available(), g.qty());
        List<Long> serialDetails = freeSerials(inv.id(), g.serials());
        Long movementId = repository.insertMovement(movement(doc, g, inv.id(),
                new MovementEntry("EXPORT", g.qty().negate(), null, HOLD, null), null));
        for (int i = 0; i < serialDetails.size(); i++) {
            repository.insertMovementDetail(movementId, serialDetails.get(i), g.serials().get(i),
                    BigDecimal.ONE.negate(), g.unitPrice(), user());
        }
        repository.saveQuantities(inv.id(), inv.totalQty(), inv.holdQty().add(g.qty()), user());
    }

    /** Duyệt: cộng/trừ tồn. Phiếu xuất dùng lại dòng HOLD khớp (kho × hàng × SL); dòng HOLD lệch thì hủy. */
    private void post(DocHeader doc, String effect, List<Movement> movements) {
        List<StockDocLines.Group> groups = StockDocLines.read(repository, doc.getDocHeaderId(), messageHelper);
        List<Movement> holds = new ArrayList<>(movements.stream().filter(m -> HOLD.equals(m.status())).toList());
        // Dòng giữ không còn khớp dòng hàng hiện tại thì nhả TRƯỚC — kẻo phần giữ cũ chặn nhầm "vượt tồn".
        List<Movement> stale = holds.stream().filter(h -> groups.stream().noneMatch(g -> matches(h, g))).toList();
        stale.forEach(h -> writer.cancel(h, doc.getDocNo(), user()));
        holds.removeAll(stale);
        LocalDate movementDate = movementDate(doc);
        // Tích lượng kho sử dụng (m²) của phiếu nhập vật tư: chia theo SL cho các nhóm hàng (StockUsedArea)
        List<BigDecimal> areas = IN.equals(effect)
                ? StockUsedArea.split(StockUsedArea.ofVoucher(repository, doc.getDocHeaderId()),
                        groups.stream().map(StockDocLines.Group::qty).toList())
                : List.of();
        for (int i = 0; i < groups.size(); i++) {
            StockDocLines.Group g = groups.get(i);
            if (IN.equals(effect)) {
                importGroup(doc, g, movementDate, areas.get(i));
            } else {
                exportGroup(doc, g, holds, movementDate);
            }
        }
        holds.forEach(h -> writer.cancel(h, doc.getDocNo(), user()));
        log.info("Ghi sổ kho xong: phiếu id={}", doc.getDocHeaderId());
    }

    private void importGroup(DocHeader doc, StockDocLines.Group g, LocalDate movementDate, BigDecimal usedArea) {
        Inventory inv = repository.lockInventory(g.warehouseId(), g.goodsId())
                .orElseGet(() -> repository.createInventory(g.warehouseId(), g.goodsId(), user()));
        BigDecimal total = inv.totalQty().add(g.qty());
        StockPostingWriter.Received received = writer.receive(inv.id(), g, usedArea, doc.getDocNo(), user());
        Long movementId = repository.insertMovement(movement(doc, g, inv.id(),
                new MovementEntry("IMPORT", g.qty(), total, APPROVED, received.fromMovementId()), movementDate));
        received.details().forEach(d -> repository.insertMovementDetail(movementId, d, g.unitPrice(), user()));
        repository.saveQuantities(inv.id(), total, inv.holdQty(), user());
    }

    private void exportGroup(DocHeader doc, StockDocLines.Group g, List<Movement> holds, LocalDate movementDate) {
        if (g.serials().isEmpty() && repository.serialTracked(g.warehouseId(), g.goodsId())) {
            // Hàng quản lý theo serial (cờ mặt hàng, hoặc tồn tại vị trí đã có dòng serial từ Nhập hàng vào kho): duyệt
            // phiếu xuất CHƯA trừ tồn — chỉ tạm giữ; trừ khi lưu serial ở màn Xuất hàng theo serial
            // (xuat-hang-theo-serial.md §Quy tắc tồn kho, BR5/BR6).
            Optional<Movement> held = holds.stream().filter(h -> matches(h, g)).findFirst();
            if (held.isPresent()) {
                holds.remove(held.get());
            } else {
                holdGroup(doc, g);
            }
            return;
        }
        Inventory inv = lockExisting(g);
        Optional<Movement> held = holds.stream()
                .filter(h -> h.inventoryId().equals(inv.id()) && h.totalQty().negate().compareTo(g.qty()) == 0)
                .findFirst();
        held.ifPresent(holds::remove);
        BigDecimal heldQty = held.isPresent() ? g.qty() : BigDecimal.ZERO;
        requireAvailable(g, held.isPresent() ? inv.totalQty() : inv.available(), g.qty());
        BigDecimal total = inv.totalQty().subtract(g.qty());
        Long movementId;
        if (held.isPresent()) {
            movementId = held.get().id();
            repository.approveMovement(movementId, total, LocalDateTime.now(ZoneId.systemDefault()), movementDate, user());
        } else {
            List<Long> serialDetails = freeSerials(inv.id(), g.serials());
            movementId = repository.insertMovement(movement(doc, g, inv.id(),
                    new MovementEntry("EXPORT", g.qty().negate(), total, APPROVED, null), movementDate));
            for (int i = 0; i < serialDetails.size(); i++) {
                repository.insertMovementDetail(movementId, serialDetails.get(i), g.serials().get(i),
                        BigDecimal.ONE.negate(), g.unitPrice(), user());
            }
        }
        boolean service = serviceMethods.isService(doc.getMethod());
        writer.dispatchSerials(movementId, service, doc.getDocNo(), user());
        writer.consumeLots(inv.id(), movementId, g.bulkQty(), g.unitPrice(), user());
        repository.saveQuantities(inv.id(), total, inv.holdQty().subtract(heldQty), user());
    }

    /** Dòng biến động khớp nhóm hàng: cùng (kho × hàng) và cùng số lượng (bỏ dấu nhập/xuất). */
    private boolean matches(Movement row, StockDocLines.Group g) {
        return repository.lockInventory(g.warehouseId(), g.goodsId())
                .map(inv -> inv.id().equals(row.inventoryId()) && row.totalQty().abs().compareTo(g.qty()) == 0)
                .orElse(false);
    }

    private Inventory lockExisting(StockDocLines.Group g) {
        return repository.lockInventory(g.warehouseId(), g.goodsId()).orElseThrow(() -> new ValidationException(
                messageHelper.getMessage("stock.notInStock", label(g), g.warehouseId())));
    }

    private void requireAvailable(StockDocLines.Group g, BigDecimal available, BigDecimal need) {
        if (need.compareTo(available) > 0) {
            throw new ValidationException(messageHelper.getMessage("stock.exceeded", label(g), g.warehouseId(),
                    available.stripTrailingZeros().toPlainString(), need.stripTrailingZeros().toPlainString()));
        }
    }

    /** Serial phải còn trong kho và chưa bị phiếu khác giữ. */
    private List<Long> freeSerials(Long inventoryId, List<String> serials) {
        List<Long> ids = new ArrayList<>();
        for (String serial : serials) {
            Long id = repository.serialDetail(inventoryId, serial, true)
                    .filter(d -> !OUT_FOR_SERVICE.equals(d.condition()))
                    .map(StockPostingRepository.Detail::id)
                    .orElseThrow(() -> new ValidationException(
                            messageHelper.getMessage("stock.serial.notAvailable", serial)));
            ids.add(id);
        }
        return ids;
    }

    /** Phần thay đổi giữa các lần ghi biến động: loại, SL có dấu, số dư sau, trạng thái, biến động gốc. */
    private record MovementEntry(String type, BigDecimal qty, BigDecimal balance, String status,
                                 Long fromMovementId) {
    }

    private NewMovement movement(DocHeader doc, StockDocLines.Group g, Long inventoryId, MovementEntry entry,
                                 LocalDate movementDate) {
        LocalDateTime approvedAt = APPROVED.equals(entry.status()) ? LocalDateTime.now(ZoneId.systemDefault()) : null;
        return new NewMovement(inventoryId, entry.type(), entry.qty(), entry.balance(), g.warehouseId(), g.goodsId(),
                doc.getMethod(), doc.getDocHeaderId(), entry.fromMovementId(), approvedAt, movementDate,
                entry.status(), user());
    }

    /** Ngày nhập/xuất ghi trên phiếu (cho lùi ngày); không có thì ngày duyệt. */
    private LocalDate movementDate(DocHeader doc) {
        return repository.headerAttr(doc.getDocHeaderId(), MOVEMENT_DATE_KEYS)
                .flatMap(StockPostingServiceImpl::parseDate)
                .orElse(LocalDate.now(ZoneId.systemDefault()));
    }

    static Optional<LocalDate> parseDate(String value) {
        try {
            if (value.length() >= 10 && value.charAt(4) == '-') {
                return Optional.of(LocalDate.parse(value.substring(0, 10)));
            }
            if (value.length() >= 10 && value.charAt(2) == '/') {
                return Optional.of(LocalDate.parse(value.substring(0, 10),
                        java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            }
        } catch (java.time.DateTimeException e) {
            log.warn("Ngày nhập/xuất trên phiếu không đọc được: {}", value);
        }
        return Optional.empty();
    }

    private static String label(StockDocLines.Group g) {
        return g.goodsName() != null ? g.goodsName() : String.valueOf(g.goodsId());
    }

    private static String user() {
        return CoreUtils.getUsername();
    }
}
