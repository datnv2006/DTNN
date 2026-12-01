package com.fis.inventory.service.impl;

import com.fis.datapermission.context.DataScopeContext;
import com.fis.inventory.dto.QualityMonthlyLocationNodeDto;
import com.fis.inventory.entity.Warehouse;
import com.fis.inventory.repository.WarehouseRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.fis.inventory.service.impl.WarehouseTreeHelper.BRANCH;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.BUILDING;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.COMPARTMENT;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.LOT;
import static com.fis.inventory.service.impl.WarehouseTreeHelper.SITE;

/**
 * Cây kho (WAREHOUSE) cho màn "Import báo cáo chất lượng theo tháng": suy Chi cục / Điểm kho / Kho / Ngăn-lô của một bản
 * ghi, đối chiếu Mã Kho + Mã ngăn/lô của file nhập, liệt kê Danh mục kho cho sheet "DM kho", dựng cây chọn vị trí.
 *
 * <p><b>Ngăn/lô lưu được</b> (md dòng 54): nút Lô, hoặc Ngăn KHÔNG chia lô. Cây DEV trộn 2 hình thái — Lô lồng trong Ngăn
 * hoặc Lô ngang hàng Ngăn dưới Nhà kho — nên Nhà kho/Điểm kho/Chi cục luôn suy bằng cách đi lên theo {@code PARENT_ID}
 * tới đúng cấp, không đếm số tầng.</p>
 *
 * <p>Phạm vi dữ liệu: tra theo MÃ (file nhập, Danh mục kho) đi qua phân quyền dữ liệu của người dùng; còn dựng chuỗi tổ
 * tiên để HIỂN THỊ tên (và nhận biết ngăn có chia lô) bỏ phân quyền — chuỗi không được đứt vì một cấp trên nằm ngoài phạm vi.</p>
 */
@Component
@RequiredArgsConstructor
public class QualityMonthlyLocations {

    /** Cấp hiện trên cây chọn vị trí — Cục (DEPT) và nút Bộ/Ngành gốc bỏ qua, cây bắt đầu từ Chi cục (md dòng 54). */
    private static final Set<String> VISIBLE_LEVELS = Set.of(BRANCH, SITE, BUILDING, COMPARTMENT, LOT);

    private static final Comparator<Warehouse> TREE_ORDER = Comparator
            .comparing(Warehouse::getSortOrder, Comparator.nullsLast(Comparator.naturalOrder()))
            .thenComparing(w -> w.getCode() == null ? "" : w.getCode(), String.CASE_INSENSITIVE_ORDER);

    private final WarehouseRepository warehouseRepository;
    private final WarehouseTreeHelper treeHelper;

    // ------------------------------------------------------------------------------------------------ hiển thị

    /** Vị trí hiển thị của một Ngăn/lô. */
    public record Info(Long id, String binCode, String binName, String buildingCode, String buildingName,
                       String siteLabel, String branchName) {
    }

    /** Suy Chi cục / Điểm kho / Kho / Ngăn-lô của các Ngăn/lô (id không có trong cây bị bỏ). */
    public Map<Long, Info> describe(Collection<Long> warehouseIds) {
        Set<Long> ids = warehouseIds == null ? Set.of()
                : warehouseIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
        if (ids.isEmpty()) {
            return Map.of();
        }
        return DataScopeContext.runUnscoped(() -> {
            Map<Long, Warehouse> nodes = treeHelper.ancestorsOf(ids);
            Map<Long, Info> out = new HashMap<>();
            for (Long id : ids) {
                Warehouse node = nodes.get(id);
                if (node != null) {
                    out.put(id, infoOf(node, nodes));
                }
            }
            return out;
        });
    }

    static Info infoOf(Warehouse node, Map<Long, Warehouse> nodes) {
        Warehouse building = WarehouseTreeHelper.nodeAt(node, nodes, BUILDING);
        Warehouse site = WarehouseTreeHelper.nodeAt(node, nodes, SITE);
        Warehouse branch = WarehouseTreeHelper.nodeAt(node, nodes, BRANCH);
        return new Info(node.getId(), node.getCode(), binName(node, nodes),
                building == null ? null : building.getCode(), building == null ? null : building.getName(),
                site == null ? null : codeAndName(site), branch == null ? null : branch.getName());
    }

    /** Tên ngăn (ngăn không chia lô) hoặc "Tên ngăn - Tên lô" (Lô lồng trong Ngăn); Lô ngang hàng Ngăn chỉ có tên lô. */
    static String binName(Warehouse node, Map<Long, Warehouse> nodes) {
        if (LOT.equals(node.getWhLevel()) && node.getParentId() != null) {
            Warehouse parent = nodes.get(node.getParentId());
            if (parent != null && COMPARTMENT.equals(parent.getWhLevel())) {
                return parent.getName() + " - " + node.getName();
            }
        }
        return node.getName();
    }

    private static String codeAndName(Warehouse node) {
        return node.getCode() + " - " + node.getName();
    }

    // ------------------------------------------------------------------------------------------------ Danh mục kho

    /** Một dòng sheet "DM kho": Ngăn/lô lưu được cùng chuỗi Chi cục › Điểm kho › Nhà kho. */
    public record LeafRow(Long warehouseId, String branchCode, String branchName, String siteCode, String siteName,
                          String buildingCode, String buildingName, String binCode, String binName, boolean lot) {
    }

    /**
     * Mọi Ngăn/lô lưu được (Lô, hoặc Ngăn không chia lô) có đủ Nhà kho, theo thứ tự Chi cục › Điểm kho › Nhà kho › Ngăn
     * (md dòng 80). Chỉ nút người dùng thấy theo phân quyền dữ liệu, bỏ kho ngừng dùng.
     */
    public List<LeafRow> allLeaves() {
        Map<Long, Warehouse> all = treeHelper.allNodes();
        Map<Long, List<Warehouse>> children = new HashMap<>();
        Set<Long> compartmentsWithLots = new HashSet<>();
        for (Warehouse node : all.values()) {
            if (node.getParentId() != null) {
                children.computeIfAbsent(node.getParentId(), k -> new ArrayList<>()).add(node);
            }
            if (LOT.equals(node.getWhLevel()) && node.getParentId() != null) {
                Warehouse parent = all.get(node.getParentId());
                if (parent != null && COMPARTMENT.equals(parent.getWhLevel())) {
                    compartmentsWithLots.add(parent.getId());
                }
            }
        }
        List<Warehouse> branches = all.values().stream()
                .filter(w -> BRANCH.equals(w.getWhLevel()) && isActive(w)).sorted(TREE_ORDER).toList();
        List<LeafRow> rows = new ArrayList<>();
        for (Warehouse branch : branches) {
            walk(branch, all, children, compartmentsWithLots, rows);
        }
        return rows;
    }

    private void walk(Warehouse node, Map<Long, Warehouse> all, Map<Long, List<Warehouse>> children,
                      Set<Long> compartmentsWithLots, List<LeafRow> rows) {
        if (isSavable(node, compartmentsWithLots)) {
            Info info = infoOf(node, all);
            Warehouse building = WarehouseTreeHelper.nodeAt(node, all, BUILDING);
            Warehouse site = WarehouseTreeHelper.nodeAt(node, all, SITE);
            Warehouse branch = WarehouseTreeHelper.nodeAt(node, all, BRANCH);
            if (building != null) {
                rows.add(new LeafRow(node.getId(), branch == null ? null : branch.getCode(),
                        info.branchName(), site == null ? null : site.getCode(), site == null ? null : site.getName(),
                        building.getCode(), building.getName(), node.getCode(), info.binName(), LOT.equals(node.getWhLevel())));
            }
            return;
        }
        for (Warehouse child : children.getOrDefault(node.getId(), List.of()).stream().filter(QualityMonthlyLocations::isActive)
                .sorted(TREE_ORDER).toList()) {
            walk(child, all, children, compartmentsWithLots, rows);
        }
    }

    private static boolean isActive(Warehouse node) {
        return node.getStatus() == null || node.getStatus() != 0;
    }

    /** Lô, hoặc Ngăn không chia lô. */
    private static boolean isSavable(Warehouse node, Set<Long> compartmentsWithLots) {
        return LOT.equals(node.getWhLevel())
                || (COMPARTMENT.equals(node.getWhLevel()) && !compartmentsWithLots.contains(node.getId()));
    }

    // ------------------------------------------------------------------------------------------------ nhập file

    /** Kết quả đối chiếu một dòng file: Ngăn/lô hợp lệ, hoặc khoá thông báo lỗi + tham số. */
    public record Resolution(Warehouse leaf, String errorKey, Object[] args) {
        static Resolution ok(Warehouse leaf) {
            return new Resolution(leaf, null, new Object[0]);
        }

        static Resolution error(String key, Object... args) {
            return new Resolution(null, key, args);
        }

        public boolean valid() {
            return leaf != null;
        }
    }

    /** Đối chiếu Mã Kho + Mã ngăn/lô của cả file — nạp mã MỘT lượt, rồi tra trong bộ nhớ từng dòng. */
    public ImportLookup importLookup(Collection<String> codes) {
        Set<String> queryCodes = new LinkedHashSet<>();
        for (String code : codes) {
            if (code != null && !code.isBlank()) {
                queryCodes.add(code.trim());
                queryCodes.add(code.trim().toUpperCase(Locale.ROOT));
            }
        }
        Map<String, List<Warehouse>> byCode = new HashMap<>();
        for (Warehouse node : Chunks.apply(queryCodes, warehouseRepository::findByCodeIn)) {
            if (node.getCode() != null && isActive(node)) {
                byCode.computeIfAbsent(node.getCode().trim().toUpperCase(Locale.ROOT), k -> new ArrayList<>()).add(node);
            }
        }
        List<Long> leafCandidateIds = byCode.values().stream().flatMap(List::stream)
                .filter(w -> LOT.equals(w.getWhLevel()) || COMPARTMENT.equals(w.getWhLevel()))
                .map(Warehouse::getId).distinct().toList();
        Map<Long, Warehouse> chain = DataScopeContext.runUnscoped(() -> treeHelper.ancestorsOf(leafCandidateIds));
        List<Long> compartmentIds = leafCandidateIds.stream().map(chain::get).filter(Objects::nonNull)
                .filter(w -> COMPARTMENT.equals(w.getWhLevel())).map(Warehouse::getId).toList();
        Set<Long> compartmentsWithLots = compartmentIds.isEmpty() ? Set.of()
                : DataScopeContext.runUnscoped(() -> Chunks.apply(compartmentIds, warehouseRepository::findByParentIdIn))
                        .stream().filter(w -> LOT.equals(w.getWhLevel())).map(Warehouse::getParentId)
                        .collect(Collectors.toSet());
        return new ImportLookup(byCode, chain, compartmentsWithLots);
    }

    /** Bộ tra mã của MỘT lần nhập file. */
    public static final class ImportLookup {
        private final Map<String, List<Warehouse>> byCode;
        private final Map<Long, Warehouse> chain;
        private final Set<Long> compartmentsWithLots;

        ImportLookup(Map<String, List<Warehouse>> byCode, Map<Long, Warehouse> chain, Set<Long> compartmentsWithLots) {
            this.byCode = byCode;
            this.chain = chain;
            this.compartmentsWithLots = compartmentsWithLots;
        }

        /**
         * Thứ tự kiểm theo md dòng 93-96: Mã Kho phải là nhà kho; Mã ngăn/lô phải là ngăn hoặc lô; ngăn/lô phải thuộc nhà
         * kho đã nhập; ngăn đã chia lô thì phải nhập mã lô.
         */
        public Resolution resolve(String buildingCode, String binCode) {
            Warehouse building = pick(buildingCode, BUILDING);
            if (building == null) {
                return Resolution.error("qualityMonthly.import.buildingNotFound", buildingCode);
            }
            Warehouse leaf = pick(binCode, LOT, COMPARTMENT);
            if (leaf == null) {
                return Resolution.error("qualityMonthly.import.binNotFound", binCode);
            }
            Warehouse owner = WarehouseTreeHelper.nodeAt(leaf, chain, BUILDING);
            if (owner == null || !Objects.equals(owner.getId(), building.getId())) {
                return Resolution.error("qualityMonthly.import.binNotInBuilding", binCode, buildingCode);
            }
            if (COMPARTMENT.equals(leaf.getWhLevel()) && compartmentsWithLots.contains(leaf.getId())) {
                return Resolution.error("qualityMonthly.import.compartmentHasLots", binCode);
            }
            return Resolution.ok(leaf);
        }

        private Warehouse pick(String code, String... levels) {
            if (code == null) {
                return null;
            }
            List<Warehouse> nodes = byCode.getOrDefault(code.trim().toUpperCase(Locale.ROOT), List.of());
            for (String level : levels) {
                for (Warehouse node : nodes) {
                    if (level.equals(node.getWhLevel())) {
                        return node;
                    }
                }
            }
            return null;
        }
    }

    // ------------------------------------------------------------------------------------------------ cây chọn

    /**
     * Cây Chi cục › Điểm kho › Nhà kho › Ngăn › Lô chỉ gồm nhánh dẫn tới Ngăn/lô lưu được trong {@code candidateIds} (đang
     * chứa hàng của mẫu) và tới {@code includeId} (vị trí đang lưu của bản ghi — luôn hiện để mở bản cũ còn thấy vị trí).
     */
    public List<QualityMonthlyLocationNodeDto> tree(Collection<Long> candidateIds, Long includeId) {
        Set<Long> seeds = new LinkedHashSet<>();
        if (candidateIds != null) {
            candidateIds.stream().filter(Objects::nonNull).forEach(seeds::add);
        }
        if (includeId != null) {
            seeds.add(includeId);
        }
        if (seeds.isEmpty()) {
            return List.of();
        }
        return DataScopeContext.runUnscoped(() -> buildTree(seeds, includeId));
    }

    private List<QualityMonthlyLocationNodeDto> buildTree(Set<Long> seeds, Long includeId) {
        Map<Long, Warehouse> nodes = treeHelper.ancestorsOf(seeds);
        List<Long> compartmentIds = seeds.stream().map(nodes::get).filter(Objects::nonNull)
                .filter(w -> COMPARTMENT.equals(w.getWhLevel())).map(Warehouse::getId).toList();
        Set<Long> compartmentsWithLots = compartmentIds.isEmpty() ? Set.of()
                : Chunks.apply(compartmentIds, warehouseRepository::findByParentIdIn).stream()
                        .filter(w -> LOT.equals(w.getWhLevel())).map(Warehouse::getParentId).collect(Collectors.toSet());

        Set<Long> leaves = seeds.stream().map(nodes::get).filter(Objects::nonNull)
                .filter(w -> isSavable(w, compartmentsWithLots)).map(Warehouse::getId)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> keep = new HashSet<>();
        leaves.forEach(leafId -> addChain(leafId, nodes, keep));
        // includeId không phải Ngăn/lô lưu được (dữ liệu cũ) vẫn hiện để không mất vị trí đang lưu
        if (includeId != null && !leaves.contains(includeId)) {
            addChain(includeId, nodes, keep);
        }

        Map<Long, QualityMonthlyLocationNodeDto> dtos = new HashMap<>();
        for (Warehouse node : nodes.values()) {
            if (keep.contains(node.getId()) && VISIBLE_LEVELS.contains(node.getWhLevel())) {
                dtos.put(node.getId(), QualityMonthlyLocationNodeDto.builder()
                        .id(node.getId()).code(node.getCode()).name(node.getName()).whLevel(node.getWhLevel())
                        .leaf(leaves.contains(node.getId())).children(new ArrayList<>()).build());
            }
        }
        List<QualityMonthlyLocationNodeDto> roots = new ArrayList<>();
        nodes.values().stream().filter(n -> dtos.containsKey(n.getId())).sorted(TREE_ORDER).forEach(node -> {
            Warehouse parent = nearestVisibleParent(node, nodes, dtos);
            QualityMonthlyLocationNodeDto dto = dtos.get(node.getId());
            if (parent == null) {
                roots.add(dto);
            } else {
                dtos.get(parent.getId()).getChildren().add(dto);
            }
        });
        return roots;
    }

    /** Thêm nút và mọi tổ tiên của nó vào {@code keep}, dừng khi gặp nút đã thêm. */
    private static void addChain(Long startId, Map<Long, Warehouse> nodes, Set<Long> keep) {
        Warehouse cur = nodes.get(startId);
        while (cur != null && keep.add(cur.getId())) {
            cur = cur.getParentId() == null ? null : nodes.get(cur.getParentId());
        }
    }

    /** Tổ tiên gần nhất đang hiện trên cây (bỏ qua Cục / nút không hiện). */
    private static Warehouse nearestVisibleParent(Warehouse node, Map<Long, Warehouse> nodes,
                                                  Map<Long, QualityMonthlyLocationNodeDto> dtos) {
        Warehouse cur = node.getParentId() == null ? null : nodes.get(node.getParentId());
        int guard = 0;
        while (cur != null && !dtos.containsKey(cur.getId()) && guard++ < 10) {
            cur = cur.getParentId() == null ? null : nodes.get(cur.getParentId());
        }
        return cur;
    }
}
