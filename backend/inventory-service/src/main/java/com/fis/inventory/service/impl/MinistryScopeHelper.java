package com.fis.inventory.service.impl;

import com.fis.core.exception.NotFoundException;
import com.fis.core.helper.MessageHelper;
import com.fis.inventory.dto.MinistryOptionDto;
import com.fis.inventory.dto.QualityOptionDto;
import com.fis.inventory.entity.StockMovement;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.StockMovementRepository;
import com.fis.inventory.repository.WarehouseRepository;
import com.fis.inventory.service.MinistryCatalogService;
import com.fis.inventory.service.StockLedgerService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Phạm vi kho của Bộ/Ngành: kho thuộc Bộ nào = nút gốc cây kho (đi ngược PARENT_ID tới nút không cha, không cấp), mã
 * nút gốc = mã Bộ. Bộ của một bản ghi Nhập/Xuất luôn suy từ KHO của nó (không suy từ danh mục hàng — một danh mục có thể
 * thuộc nhiều Bộ). Chỉ Bộ/Ngành có cờ DTQG; nhánh Cục DTNN (dưới Bộ Tài chính) không thuộc phạm vi.
 */
@Component
@RequiredArgsConstructor
class MinistryScopeHelper {

    private static final int MAX_DEPTH = 10;

    private final MinistryCatalogService catalogService;
    private final WarehouseRepository warehouseRepository;
    private final StockMovementRepository movementRepository;
    private final MessageHelper messageHelper;

    /** Kho thuộc một Bộ (hoặc mọi Bộ DTQG khi mã trống), giữ thứ tự mã. */
    Map<Long, QualityOptionDto> warehouses(String ministryCode) {
        Map<Long, QualityOptionDto> out = new LinkedHashMap<>();
        if (ministryCode != null && !ministryCode.isBlank()) {
            // Chỉ Bộ DTQG: mã BTC / mã lạ không được mở sang nhánh kho Cục.
            String code = ministryCode.trim();
            boolean dtqg = catalogService.getMinistries().stream().anyMatch(m -> code.equals(m.getCode()));
            if (dtqg) {
                catalogService.getWarehouses(code).forEach(w -> out.put(w.getValue(), w));
            }
            return out;
        }
        for (MinistryOptionDto m : catalogService.getMinistries()) {
            catalogService.getWarehouses(m.getCode()).forEach(w -> out.put(w.getValue(), w));
        }
        return out;
    }

    /** warehouseId → mã Bộ DTQG (nút gốc); kho không thuộc Bộ DTQG nào thì vắng mặt. */
    Map<Long, String> ministryCodeOf(Collection<Long> warehouseIds) {
        Set<String> dtqgCodes = catalogService.getMinistries().stream().map(MinistryOptionDto::getCode)
                .collect(Collectors.toSet());
        Map<Long, Warehouse> known = loadAncestors(warehouseIds);
        Map<Long, String> out = new HashMap<>();
        for (Long id : warehouseIds) {
            String code = rootCode(id, known);
            if (code != null && dtqgCodes.contains(code)) {
                out.put(id, code);
            }
        }
        return out;
    }

    /**
     * Bản ghi APPROVED đúng chiều và nằm trong kho của một Bộ/Ngành DTQG; id của phân hệ khác (Cục, BTC) hoặc đã hủy coi
     * như không tồn tại.
     */
    StockMovement loadMovement(Long id, MinistryDirection direction) {
        return checkScope(movementRepository.findById(id).orElseThrow(() -> notFound(id, direction)), id, direction);
    }

    /** Như {@link #loadMovement} nhưng KHÓA dòng (sửa/xóa đồng thời cùng bản ghi chạy tuần tự, người sau nhận 404). */
    StockMovement loadMovementForUpdate(Long id, MinistryDirection direction) {
        return checkScope(movementRepository.lockById(id).orElseThrow(() -> notFound(id, direction)), id, direction);
    }

    private StockMovement checkScope(StockMovement mv, Long id, MinistryDirection direction) {
        boolean sameKind = direction.ledgerType.equals(mv.getMovementType())
                && StockLedgerService.STATUS_APPROVED.equals(mv.getMovementStatus())
                && createdByMinistryScreen(mv, direction);
        if (!sameKind || mv.getWarehouseId() == null
                || !ministryCodeOf(List.of(mv.getWarehouseId())).containsKey(mv.getWarehouseId())) {
            throw notFound(id, direction);
        }
        return mv;
    }

    /** Phiếu do màn Bộ/Ngành tạo không bao giờ có VOUCHER_ID / ORDER_ID / DECISION_ID và có Loại nhập/xuất của màn. */
    private boolean createdByMinistryScreen(StockMovement mv, MinistryDirection direction) {
        boolean noDocument = mv.getVoucherId() == null && mv.getOrderId() == null && mv.getDecisionId() == null;
        return noDocument && catalogService.getMethods(direction.methodDirection()).stream()
                .anyMatch(m -> m.getCode() != null && m.getCode().equals(mv.getMethod()));
    }

    private NotFoundException notFound(Long id, MinistryDirection direction) {
        return new NotFoundException(messageHelper.getMessage(direction.messagePrefix + ".notFound", String.valueOf(id)));
    }

    private Map<Long, Warehouse> loadAncestors(Collection<Long> warehouseIds) {
        Map<Long, Warehouse> known = new HashMap<>();
        Set<Long> frontier = new LinkedHashSet<>(warehouseIds);
        for (int depth = 0; depth < MAX_DEPTH && !frontier.isEmpty(); depth++) {
            Set<Long> next = new LinkedHashSet<>();
            for (Warehouse w : Chunks.apply(frontier, warehouseRepository::findByIdIn)) {
                known.put(w.getId(), w);
                if (w.getParentId() != null && !known.containsKey(w.getParentId())) {
                    next.add(w.getParentId());
                }
            }
            frontier = next;
        }
        return known;
    }

    /** Mã nút gốc Bộ/Ngành của một kho; null nếu kho chính là nút gốc hoặc cây không kết thúc ở nút gốc Bộ. */
    private static String rootCode(Long warehouseId, Map<Long, Warehouse> known) {
        Warehouse cur = known.get(warehouseId);
        for (int i = 0; cur != null && i < MAX_DEPTH; i++) {
            if (cur.getParentId() == null) {
                boolean ministryRoot = cur.getWhLevel() == null && !cur.getId().equals(warehouseId);
                return ministryRoot ? cur.getCode() : null;
            }
            cur = known.get(cur.getParentId());
        }
        return null;
    }
}
