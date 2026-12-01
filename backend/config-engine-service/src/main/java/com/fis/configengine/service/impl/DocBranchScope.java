package com.fis.configengine.service.impl;

import com.business.common.service.support.DocExecutionConfig;

import com.fis.configengine.entity.DocHeader;
import com.fis.configengine.entity.Warehouse;
import com.fis.configengine.repository.WarehouseRepository;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** Chi cục (kho cấp BRANCH) của chứng từ / Quyết định — dùng chung cho cây Quyết định và kiểm liên kết khi lưu. */
@Slf4j
@Service
@RequiredArgsConstructor
public class DocBranchScope {

    /** Cột lưới mang Chi cục (vd lưới phân bổ của Quyết định cấp Cục). */
    static final String BRANCH_COL = "BRANCH_UNIT_ID";
    /** Cột kho (đầu form hoặc lưới) — Chi cục = kho cha cấp BRANCH. */
    static final String WAREHOUSE_COL = "WAREHOUSE_ID";
    static final String STOREHOUSE_COL = "STOREHOUSE_ID";
    private static final String WH_LEVEL_BRANCH = "BRANCH";
    /** Cây kho tối đa Cục → Chi cục → Điểm kho → Nhà kho → Ngăn → Lô; chặn PARENT_ID vòng. */
    private static final int MAX_DEPTH = 10;
    /** Điểm kho của QĐ đồng bộ từ hệ thống tích hợp cùng số — chi tiết giao kho không nhập trên form. */
    private static final String SYNC_WAREHOUSES_SQL = """
            SELECT dd.WAREHOUSE_ID
            FROM SYNC_DECISION_DETAIL dd
            JOIN SYNC_DECISION d ON d.DECISION_ID = dd.DECISION_ID
            WHERE d.DECISION_NO = :decisionNo AND d.STATUS = 1 AND dd.WAREHOUSE_ID IS NOT NULL
            ORDER BY dd.SEQ_NO
            """;

    private final WarehouseRepository warehouseRepository;
    private final DocExecutionConfig exec;
    private final DocWorkflowSupport workflow;
    private final EntityManager entityManager;
    private final PlatformTransactionManager transactionManager;

    /** Đệm đọc theo lượt (cây kho, điểm kho QĐ đồng bộ); null khi dựng tay trong test = đọc thẳng như cũ. */
    private DocReadCache readCache;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    void setReadCache(DocReadCache readCache) {
        this.readCache = readCache;
    }

    /** Cột Đi/Đến của lưới điều chuyển (vd QĐ điều chuyển giữa các Chi cục). */
    private String transferDirectionField() {
        return exec.text("transfer-direction-field");
    }

    /** Giá trị dòng Đi (cách nhau dấu phẩy): Chi cục xuất đi không mở nhánh nhập (chốt BA 1.10). */
    private String transferOutgoingValues() {
        return exec.text("transfer-outgoing-values");
    }

    /** {@link #branchesOf(Map, Map, String)} trên dữ liệu đã lưu của {@code h}. */
    public Set<Long> branchesOf(DocHeader h) {
        DocReadCache.Partial p = readCache == null ? null : readCache.partial(h.getDocHeaderId(),
                Set.of(WAREHOUSE_COL, STOREHOUSE_COL), Set.of(BRANCH_COL, WAREHOUSE_COL));
        if (p != null) {
            // Trong lượt đệm: chỉ đọc đúng các ô hàm dưới dùng (ô kho đầu form, cột Chi cục / kho của lưới), theo nhóm anh em
            return branchesOf(p.attrs(), p.grids(), h.getDocNo());
        }
        return branchesOf(workflow.getAttrs(h), workflow.getGridAttrs(h.getDocHeaderId()), h.getDocNo());
    }

    /**
     * Mọi Chi cục của chứng từ: cột Chi cục trong lưới + Chi cục của ô kho (đầu form và lưới). Không suy được từ form
     * thì theo điểm kho của QĐ đồng bộ cùng số. Rỗng = không biết (vd QĐ cấp Nhà nước/Bộ) — bên gọi không được chặn.
     */
    public Set<Long> branchesOf(Map<String, String> attrs, Map<String, List<Map<String, String>>> grids, String docNo) {
        Set<Long> branches = new LinkedHashSet<>(gridValues(grids, BRANCH_COL));
        Set<Long> warehouses = new LinkedHashSet<>();
        if (attrs != null) {
            warehouses.addAll(ids(attrs.get(WAREHOUSE_COL)));
            warehouses.addAll(ids(attrs.get(STOREHOUSE_COL)));
        }
        warehouses.addAll(gridValues(grids, WAREHOUSE_COL));
        warehouses.stream().map(this::branchAncestor).filter(Objects::nonNull).forEach(branches::add);
        if (branches.isEmpty()) {
            syncWarehouses(docNo).stream().map(this::branchAncestor).filter(Objects::nonNull).forEach(branches::add);
        }
        return branches;
    }

    /** Giá trị id kho của một cột trong mọi lưới, theo thứ tự xuất hiện, bỏ trùng. */
    public Set<Long> gridValues(Map<String, List<Map<String, String>>> grids, String column) {
        Set<Long> result = new LinkedHashSet<>();
        if (grids == null) {
            return result;
        }
        for (List<Map<String, String>> rows : grids.values()) {
            if (rows == null) {
                continue;
            }
            for (Map<String, String> row : rows) {
                result.addAll(ids(row.get(column)));
            }
        }
        return result;
    }

    /**
     * Chi cục mở nhánh nhập trên lưới của Quyết định sinh nhánh: cột Chi cục, bỏ dòng Đi của lưới điều chuyển — nhánh
     * nhập chỉ dựng theo dòng Đến (chốt BA 1.10). Lưới không có cột Đi/Đến thì lấy mọi dòng như {@link #gridValues}.
     */
    public Set<Long> branchGridIds(Map<String, List<Map<String, String>>> grids) {
        Set<Long> result = new LinkedHashSet<>();
        if (grids == null) {
            return result;
        }
        Set<String> outgoing = outgoingValues();
        for (List<Map<String, String>> rows : grids.values()) {
            if (rows == null) {
                continue;
            }
            rows.stream()
                    .filter(row -> !isOutgoing(row, outgoing))
                    .forEach(row -> result.addAll(ids(row.get(BRANCH_COL))));
        }
        return result;
    }

    /** Dòng lưới không phải dòng Đi của lưới điều chuyển (lưới không có cột Đi/Đến thì mọi dòng). */
    public boolean isIncomingRow(Map<String, String> row) {
        return !isOutgoing(row, outgoingValues());
    }

    private boolean isOutgoing(Map<String, String> row, Set<String> outgoing) {
        String value = transferDirectionField() == null ? null : row.get(transferDirectionField());
        return value != null && outgoing.contains(value.trim().toUpperCase());
    }

    private Set<String> outgoingValues() {
        if (transferOutgoingValues() == null) {
            return Set.of();
        }
        return Arrays.stream(transferOutgoingValues().split(","))
                .map(v -> v.trim().toUpperCase())
                .filter(v -> !v.isEmpty())
                .collect(Collectors.toSet());
    }

    public Long firstBranchAncestor(Collection<Long> warehouseIds) {
        for (Long warehouseId : warehouseIds) {
            Long branchId = branchAncestor(warehouseId);
            if (branchId != null) {
                return branchId;
            }
        }
        return null;
    }

    /** Kho cha cấp BRANCH (kể cả chính nó). Bỏ phạm vi quyền: cây kho là cấu trúc, không phải dữ liệu hiển thị. */
    public Long branchAncestor(Long warehouseId) {
        Long current = warehouseId;
        for (int i = 0; current != null && i < MAX_DEPTH; i++) {
            Warehouse w = find(current);
            if (w == null) {
                return null;
            }
            if (WH_LEVEL_BRANCH.equalsIgnoreCase(w.getWhLevel())) {
                return w.getId();
            }
            current = w.getParentId();
        }
        return null;
    }

    public String warehouseName(Long id) {
        Warehouse w = id == null ? null : find(id);
        return w == null ? null : w.getName();
    }

    public String warehouseNames(Collection<Long> ids) {
        return ids.stream().map(id -> {
            String name = warehouseName(id);
            return name == null ? String.valueOf(id) : name;
        }).collect(Collectors.joining(", "));
    }

    /**
     * Điểm kho của QĐ đồng bộ cùng số, theo thứ tự dòng. Chạy transaction đọc riêng, bỏ phạm vi quyền (toàn vẹn dữ
     * liệu): bảng SYNC_* tạo tay lệch cột thì chỉ ghi log — không làm hỏng cây hay chặn lưu oan.
     */
    public List<Long> syncWarehouses(String decisionNo) {
        if (decisionNo == null || decisionNo.isBlank()) {
            return List.of();
        }
        return readCache == null ? loadSyncWarehouses(decisionNo) : readCache.syncWarehouses(decisionNo, this::loadSyncWarehouses);
    }

    private List<Long> loadSyncWarehouses(String decisionNo) {
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        readOnly.setReadOnly(true);
        try {
            List<?> rows = readOnly.execute(status -> DataScopeContext.runUnscoped(() -> entityManager
                    .createNativeQuery(SYNC_WAREHOUSES_SQL)
                    .setParameter("decisionNo", decisionNo.trim())
                    .getResultList()));
            return rows == null ? List.of() : rows.stream()
                    .filter(Number.class::isInstance)
                    .map(r -> ((Number) r).longValue())
                    .distinct()
                    .toList();
        } catch (RuntimeException e) {
            log.warn("Không đọc được điểm kho của QĐ đồng bộ số {}: {}", decisionNo, e.getMessage());
            return List.of();
        }
    }

    private Warehouse find(Long id) {
        if (readCache != null) {
            return readCache.warehouse(id);
        }
        return DataScopeContext.runUnscoped(() -> warehouseRepository.findById(id)).orElse(null);
    }

    /** Ô kho có thể chứa nhiều id cách bằng dấu phẩy (vd chọn nhiều lô); giá trị không phải số thì bỏ. */
    private static Set<Long> ids(String raw) {
        Set<Long> result = new LinkedHashSet<>();
        if (raw == null || raw.isBlank()) {
            return result;
        }
        for (String part : raw.split(",")) {
            try {
                if (!part.isBlank()) {
                    result.add(Long.valueOf(part.trim()));
                }
            } catch (NumberFormatException e) {
                log.debug("Bỏ giá trị kho không phải số: {}", part);
            }
        }
        return result;
    }
}
