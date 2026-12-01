package com.fis.configengine.service.approval;

import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.datapermission.context.DataScopeContext;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Kho XUẤT PHÁT để tra người ký: chính kho chọn trên form, KHÔNG leo lên cấp SITE (hanx chốt 12/10). Từ kho này
 * category leo cây tới {@code scopeLevel} của bước ⇒ bước khai cấp Nhà kho/Ngăn-lô mới tìm được người (trước 12/10
 * xuất phát từ SITE nên leo lên không bao giờ gặp lại cấp dưới).
 *
 * <p>Form thường có 2 ô kho: {@code WAREHOUSE_ID} (đa số là Điểm kho, có khi Nhà kho/Ngăn/Lô) và {@code STOREHOUSE_ID}
 * (Nhà kho, nằm DƯỚI {@code WAREHOUSE_ID} — đo DEV 12/10: 87/102 chứng từ có cả 2 ô). Lấy ô SÂU hơn để không mất cấp;
 * 2 ô không cùng nhánh (dữ liệu lệch) thì giữ {@code WAREHOUSE_ID} — ô kho chính của 45 loại chứng từ.
 */
@Component
@RequiredArgsConstructor
public class DocFormWarehouse {

    static final String WAREHOUSE_KEY = "WAREHOUSE_ID";
    static final String STOREHOUSE_KEY = "STOREHOUSE_ID";

    /** Chặn vòng lặp khi {@code WAREHOUSE.PARENT_ID} hỏng tạo chu trình (không có FK cứng). */
    private static final int MAX_DEPTH = 16;

    private final WarehouseRepository warehouseRepository;

    /** Kho trên form, {@code null} nếu form không có ô kho hợp lệ. */
    public Warehouse fromAttrs(Map<String, String> attrs) {
        if (attrs == null) {
            return null;
        }
        Warehouse warehouse = find(attrs.get(WAREHOUSE_KEY));
        Warehouse storehouse = find(attrs.get(STOREHOUSE_KEY));
        if (storehouse == null) {
            return warehouse;
        }
        if (warehouse == null || isUnder(storehouse, warehouse.getId())) {
            return storehouse;
        }
        return warehouse;
    }

    /** {@code node} là chính {@code ancestorId} hoặc nằm dưới nó. */
    private boolean isUnder(Warehouse node, Long ancestorId) {
        Set<Long> visited = new HashSet<>();
        Warehouse current = node;
        for (int i = 0; current != null && i < MAX_DEPTH && visited.add(current.getId()); i++) {
            if (current.getId().equals(ancestorId)) {
                return true;
            }
            current = current.getParentId() == null ? null : findById(current.getParentId());
        }
        return false;
    }

    private Warehouse find(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return findById(Long.valueOf(raw.trim()));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Unscoped: tra cấu hình duyệt phải thấy mọi kho, không chỉ kho của người đang gọi. */
    private Warehouse findById(Long id) {
        return DataScopeContext.runUnscoped(() -> warehouseRepository.findById(id)).orElse(null);
    }
}
