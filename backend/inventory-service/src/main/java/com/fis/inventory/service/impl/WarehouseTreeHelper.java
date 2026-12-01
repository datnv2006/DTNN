package com.fis.inventory.service.impl;

import com.business.common.entity.SyncOrgUnit;
import com.business.common.repository.SyncOrgUnitRepository;
import com.business.common.util.VietnameseText;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Tra cứu cây kho (WAREHOUSE) dùng chung cho Thẻ kho ({@code BinCardServiceImpl}) và Thẻ kiểm kê
 * ({@code StockCardServiceImpl}) — trước đây mỗi service chép riêng một bộ hàm giống hệt.
 *
 * <p>Thẻ gắn vào nút sâu nhất (Lô, hoặc Ngăn khi bỏ trống Lô); Chi cục / Điểm kho / Nhà kho / Ngăn / Lô suy
 * ngược theo {@code PARENT_ID}. Tránh {@code findAll()} cả bảng: {@link #ancestorsOf} chỉ nạp chuỗi tổ tiên
 * của các nút cần tra, {@link #nodesUnder} chỉ nạp nhánh con (đi từng tầng bằng {@code IX_WAREHOUSE_PARENT_ID}).
 * {@link #allNodes} còn lại cho ca bắt buộc quét theo tên.</p>
 */
@Component
@RequiredArgsConstructor
public class WarehouseTreeHelper {

    /** Mức cây kho ({@code WAREHOUSE.WH_LEVEL}). */
    public static final String BRANCH = "BRANCH";
    public static final String SITE = "SITE";
    public static final String BUILDING = "BUILDING";
    public static final String COMPARTMENT = "COMPARTMENT";
    public static final String LOT = "LOT";

    /** Chặn vòng lặp khi dữ liệu cây kho hỏng (cha trỏ ngược); cây thật chỉ sâu vài cấp. */
    private static final int MAX_DEPTH = 10;

    private final WarehouseRepository warehouseRepository;
    private final SyncOrgUnitRepository syncOrgUnitRepository;

    /** Toàn bộ cây kho — chỉ dùng khi phải khớp theo tên ({@link #nodesMatchingName}). */
    public Map<Long, Warehouse> allNodes() {
        return warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getId, w -> w, (a, b) -> a));
    }

    /**
     * Chính các nút {@code nodeIds} và mọi tổ tiên của chúng — đủ để tra tên các cấp và mã QHNS. Nạp từng tầng
     * (mỗi tầng một truy vấn {@code IN}), không theo từng nút.
     */
    public Map<Long, Warehouse> ancestorsOf(Collection<Long> nodeIds) {
        Map<Long, Warehouse> found = new HashMap<>();
        Set<Long> pending = nodeIds == null ? Set.of()
                : nodeIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        for (int depth = 0; depth < MAX_DEPTH && !pending.isEmpty(); depth++) {
            Set<Long> parents = new LinkedHashSet<>();
            for (Warehouse node : warehouseRepository.findByIdIn(new ArrayList<>(pending))) {
                found.put(node.getId(), node);
                if (node.getParentId() != null && !found.containsKey(node.getParentId())) {
                    parents.add(node.getParentId());
                }
            }
            pending = parents;
        }
        return found;
    }

    /**
     * Nút {@code nodeId} và MỌI nút nằm dưới — thẻ gắn Lô hoặc Ngăn nên lọc/tính tồn theo cả nhánh con. Rỗng
     * nếu {@code nodeId} không tồn tại. Đi từng tầng (mỗi tầng một truy vấn theo {@code PARENT_ID}).
     */
    public Set<Long> nodesUnder(Long nodeId) {
        if (nodeId == null || !warehouseRepository.existsById(nodeId)) {
            return Set.of();
        }
        Set<Long> result = new LinkedHashSet<>();
        result.add(nodeId);
        List<Long> frontier = List.of(nodeId);
        for (int depth = 0; depth < MAX_DEPTH && !frontier.isEmpty(); depth++) {
            List<Long> next = new ArrayList<>();
            for (Warehouse child : warehouseRepository.findByParentIdIn(frontier)) {
                if (result.add(child.getId())) {
                    next.add(child.getId());
                }
            }
            frontier = next;
        }
        return result;
    }

    /**
     * {@link #nodesUnder} cho NHIỀU nút cùng lúc: nút → chính nó + mọi nút con. Đi từng tầng chung cho mọi nút (mỗi
     * tầng một truy vấn {@code IN}, chia lô ≤ 900), không lặp {@link #nodesUnder} theo từng nút. Nút không tồn tại
     * thì ứng với tập rỗng.
     */
    public Map<Long, Set<Long>> nodesUnderAll(Collection<Long> nodeIds) {
        Set<Long> requested = nodeIds == null ? Set.of()
                : nodeIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        Map<Long, Set<Long>> result = new HashMap<>();
        if (requested.isEmpty()) {
            return result;
        }
        Set<Long> existing = Chunks.apply(requested, warehouseRepository::findByIdIn).stream()
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
        Map<Long, List<Long>> childrenOf = new HashMap<>();
        Set<Long> visited = new HashSet<>(existing);
        List<Long> frontier = new ArrayList<>(existing);
        for (int depth = 0; depth < MAX_DEPTH && !frontier.isEmpty(); depth++) {
            List<Long> next = new ArrayList<>();
            for (Warehouse child : Chunks.apply(frontier, warehouseRepository::findByParentIdIn)) {
                childrenOf.computeIfAbsent(child.getParentId(), k -> new ArrayList<>()).add(child.getId());
                if (visited.add(child.getId())) {
                    next.add(child.getId());
                }
            }
            frontier = next;
        }
        for (Long nodeId : requested) {
            Set<Long> nodes = new LinkedHashSet<>();
            if (existing.contains(nodeId)) {
                Deque<Long> pending = new ArrayDeque<>(List.of(nodeId));
                while (!pending.isEmpty()) {
                    Long id = pending.pop();
                    if (nodes.add(id)) {
                        pending.addAll(childrenOf.getOrDefault(id, List.of()));
                    }
                }
            }
            result.put(nodeId, nodes);
        }
        return result;
    }

    /**
     * {@link #nodesUnder} cho NHIỀU nút một lượt — mỗi tầng một truy vấn cho cả lô thay vì mỗi nút một lần (tránh N+1
     * khi một trang có nhiều thẻ). Khóa = nút đầu vào; nút không tồn tại ứng với tập rỗng như {@link #nodesUnder}.
     */
    public Map<Long, Set<Long>> nodesUnderEach(Collection<Long> nodeIds) {
        Map<Long, Set<Long>> result = new HashMap<>();
        Set<Long> roots = nodeIds == null ? Set.of()
                : nodeIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        if (roots.isEmpty()) {
            return result;
        }
        roots.forEach(root -> result.put(root, new LinkedHashSet<>()));
        // Nút → các gốc chứa nó (một nút có thể nằm dưới nhiều gốc khi trang có cả Ngăn lẫn Lô con của Ngăn đó)
        Map<Long, Set<Long>> ownersOf = new HashMap<>();
        Set<Long> frontier = new LinkedHashSet<>();
        for (Warehouse node : warehouseRepository.findByIdIn(new ArrayList<>(roots))) {
            result.get(node.getId()).add(node.getId());
            ownersOf.computeIfAbsent(node.getId(), id -> new HashSet<>()).add(node.getId());
            frontier.add(node.getId());
        }
        for (int depth = 0; depth < MAX_DEPTH && !frontier.isEmpty(); depth++) {
            Set<Long> next = new LinkedHashSet<>();
            for (Warehouse child : warehouseRepository.findByParentIdIn(new ArrayList<>(frontier))) {
                Set<Long> owners = ownersOf.getOrDefault(child.getParentId(), Set.of());
                Set<Long> childOwners = ownersOf.computeIfAbsent(child.getId(), id -> new HashSet<>());
                for (Long owner : owners) {
                    if (result.get(owner).add(child.getId())) {
                        next.add(child.getId());
                    }
                    childOwners.add(owner);
                }
            }
            frontier = next;
        }
        return result;
    }

    /** Nút mà chính nó hoặc một cấp trên có tên chứa từ khóa (ô Tìm nhanh "tên hàng, nhà kho, điểm kho"). */
    public static Set<Long> nodesMatchingName(String keyword, Map<Long, Warehouse> all) {
        if (keyword == null || keyword.isBlank()) {
            return Set.of();
        }
        // Không phân biệt dấu tiếng Việt và hoa/thường — cùng cách chuẩn hóa với UnaccentedLike ở vế SQL
        String kw = VietnameseText.chuanHoa(keyword.trim());
        Set<Long> matched = all.values().stream()
                .filter(w -> w.getName() != null && VietnameseText.chuanHoa(w.getName()).contains(kw))
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
        if (matched.isEmpty()) {
            return Set.of();
        }
        return all.values().stream()
                .filter(w -> matched.stream().anyMatch(id -> hasAncestor(w, id, all)))
                .map(Warehouse::getId)
                .collect(Collectors.toSet());
    }

    /** {@code node} có chính là {@code ancestorId} hoặc nằm dưới nó không (đi ngược theo {@code PARENT_ID}). */
    public static boolean hasAncestor(Warehouse node, Long ancestorId, Map<Long, Warehouse> all) {
        Warehouse cur = node;
        int guard = 0;
        while (cur != null && guard++ < MAX_DEPTH) {
            if (ancestorId.equals(cur.getId())) {
                return true;
            }
            cur = cur.getParentId() == null ? null : all.get(cur.getParentId());
        }
        return false;
    }

    /** Nút ở mức {@code level} trong chuỗi từ {@code node} lên gốc; {@code null} nếu không có. */
    public static Warehouse nodeAt(Warehouse node, Map<Long, Warehouse> all, String level) {
        Warehouse cur = node;
        int guard = 0;
        while (cur != null && guard++ < MAX_DEPTH) {
            if (level.equals(cur.getWhLevel())) {
                return cur;
            }
            cur = cur.getParentId() == null ? null : all.get(cur.getParentId());
        }
        return null;
    }

    public static String nameAt(Warehouse node, Map<Long, Warehouse> all, String level) {
        Warehouse found = nodeAt(node, all, level);
        return found == null ? null : found.getName();
    }

    public static Long idAt(Warehouse node, Map<Long, Warehouse> all, String level) {
        Warehouse found = nodeAt(node, all, level);
        return found == null ? null : found.getId();
    }

    /**
     * Mã QHNS theo Chi cục — SYNC_ORG_UNIT nối sang cây kho qua WAREHOUSE_ID (một truy vấn cho cả lô thẻ).
     *
     * @param cardWarehouseIds nút kho của các thẻ; {@code nodes} phải chứa chuỗi tổ tiên của chúng
     * @return Chi cục (WAREHOUSE_ID) → mã QHNS; bỏ Chi cục chưa có mã
     */
    public Map<Long, String> budgetRelCodeByBranch(Collection<Long> cardWarehouseIds, Map<Long, Warehouse> nodes) {
        Set<Long> branchIds = cardWarehouseIds.stream()
                .filter(Objects::nonNull)
                .map(nodes::get)
                .filter(Objects::nonNull)
                .map(node -> idAt(node, nodes, BRANCH))
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (branchIds.isEmpty()) {
            return Map.of();
        }
        return syncOrgUnitRepository.findByWarehouseIdIn(branchIds).stream()
                .filter(orgUnit -> orgUnit.getWarehouseId() != null && orgUnit.getBudgetRelCode() != null)
                .collect(Collectors.toMap(SyncOrgUnit::getWarehouseId, SyncOrgUnit::getBudgetRelCode, (a, b) -> a));
    }
}
