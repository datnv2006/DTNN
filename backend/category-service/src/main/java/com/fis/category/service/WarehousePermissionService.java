package com.fis.category.service;

import com.fis.category.dto.WarehousePermissionDto.*;
import com.fis.category.entity.Warehouse;
import com.fis.category.entity.WarehousePermission;
import com.fis.category.repository.WarehousePermissionRepository;
import com.fis.category.repository.WarehousePermissionUserReader;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import com.fis.core.util.CoreUtils;
import com.fis.datapermission.context.DataScopeContext;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.ZoneId;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
public class WarehousePermissionService {
    private static final Set<String> LEVELS = Set.of("DEPT", "BRANCH", "SITE", "BUILDING");
    private final WarehousePermissionRepository permissions;
    private final WarehouseRepository warehouses;
    private final WarehousePermissionUserReader users;
    private final EntityManager entityManager;

    @Transactional(readOnly = true)
    public List<Node> tree() {
        return DataScopeContext.runUnscoped(() -> {
            List<Warehouse> all = warehouses.findAllByOrderBySortOrderAscIdAsc();
            List<Warehouse> rows = all.stream().filter(w -> isPermissionLevel(w.getWhLevel())).toList();
            if (rows.isEmpty()) return List.of();
            Map<Long, Long> counts = permissions.countDirectByWarehouse().stream().collect(Collectors.toMap(
                    WarehousePermissionRepository.Count::getWarehouseId, WarehousePermissionRepository.Count::getAssignedCount));
            Map<Long, Node> nodes = new LinkedHashMap<>();
            rows.forEach(w -> nodes.put(w.getId(), new Node(w.getId(), w.getCode(), w.getName(), w.getWhLevel(),
                    w.getParentId(), value(w.getStatus()), counts.getOrDefault(w.getId(), 0L), new ArrayList<>())));
            List<Node> roots = new ArrayList<>();
            for (Node node : nodes.values()) {
                // Kiểm tra chuỗi cha trước khi dựng DTO đệ quy, tránh cây lỗi gây tràn stack/JSON. Dò trên MỌI kho:
                // cha ngoài 4 cấp gán quyền (vd WH_LEVEL NULL) vẫn có thật, nút con chỉ lên gốc thay vì làm hỏng cả cây.
                ancestry(node.id(), all);
                Node parent = nodes.get(node.parentId());
                if (parent == null) roots.add(node); else parent.children().add(node);
            }
            return roots;
        });
    }

    @Transactional(readOnly = true)
    public UserPage searchUsers(String keyword, int page, int size) {
        return users.search(keyword, page, size);
    }

    @Transactional(readOnly = true)
    public Panel panel(Long warehouseId) {
        return loadPanel(warehouseId);
    }

    /** Read within the caller's transaction, including the write transaction of add/update. */
    private Panel loadPanel(Long warehouseId) {
        return DataScopeContext.runUnscoped(() -> {
            List<Warehouse> rows = warehouses.findAllByOrderBySortOrderAscIdAsc();
            List<Warehouse> chain = ancestry(warehouseId, rows);
            if (!isPermissionLevel(chain.getFirst().getWhLevel())) throw badLevel();
            List<WarehousePermission> grants = permissions.findByWarehouseIdInOrderByIdAsc(chain.stream().map(Warehouse::getId).toList());
            Map<String, User> directory = directory(grants);
            List<Assignment> direct = grants.stream().filter(p -> p.getWarehouseId().equals(warehouseId))
                    .map(p -> assignment(p, directory)).toList();
            return new Panel(direct, effective(warehouseId, chain, grants, directory));
        });
    }

    /** Tra quyền hiệu lực của người đang đăng nhập, gồm quyền từ mọi cấp cha (cả Ngăn/Lô). */
    @Transactional(readOnly = true)
    public Effective resolve(Long warehouseId, String userId) {
        return DataScopeContext.runUnscoped(() -> {
            List<Warehouse> chain = ancestry(warehouseId, warehouses.findAllByOrderBySortOrderAscIdAsc());
            List<WarehousePermission> grants = permissions.findByWarehouseIdInOrderByIdAsc(chain.stream().map(Warehouse::getId).toList())
                    .stream().filter(p -> Objects.equals(userId, p.getUserId())).toList();
            Map<String, User> directory = directory(grants);
            return effective(warehouseId, chain, grants, directory).stream().findFirst()
                    .orElse(new Effective(userId, directory.get(userId), false, false, List.of()));
        });
    }

    public Panel add(Long warehouseId, Add request) {
        return DataScopeContext.runUnscoped(() -> {
            if (request == null || request.userIds() == null || request.userIds().isEmpty() || request.userIds().size() > 100)
                throw new BadRequestException("Chọn từ 1 đến 100 người dùng.");
            Set<String> ids = new LinkedHashSet<>();
            for (String id : request.userIds()) {
                if (id == null || id.isBlank() || id.length() > 64) throw new BadRequestException("Định danh người dùng không hợp lệ.");
                ids.add(id.trim());
            }
            // Khóa nút kho để hai phiên gán đồng thời không vượt qua kiểm tra trùng.
            Warehouse node = entityManager.find(Warehouse.class, warehouseId, LockModeType.PESSIMISTIC_WRITE);
            validateNode(node, true);
            Set<String> valid = users.findByIds(ids).stream().filter(User::active).map(User::userId).collect(Collectors.toSet());
            if (!valid.containsAll(ids)) throw new BadRequestException("Có người dùng không tồn tại hoặc đã bị khóa. Hãy tải lại danh sách.");
            Set<String> assigned = permissions.findByWarehouseIdInOrderByIdAsc(List.of(warehouseId)).stream()
                    .map(WarehousePermission::getUserId).collect(Collectors.toSet());
            if (ids.stream().anyMatch(assigned::contains)) throw new BadRequestException("Có người dùng đã được gán vào kho này. Hãy tải lại danh sách.");
            LocalDateTime now = LocalDateTime.now(ZoneId.systemDefault());
            String actor = CoreUtils.getUsername();
            permissions.saveAllAndFlush(ids.stream().map(id -> WarehousePermission.builder().userId(id).warehouseId(warehouseId)
                    .canView(1).canEdit(0).status(1).createdBy(actor).createdAt(now).build()).toList());
            return loadPanel(warehouseId);
        });
    }

    public Panel update(Long id, Update request) {
        return DataScopeContext.runUnscoped(() -> {
            if (request == null || request.canView() == null || request.canEdit() == null || request.status() == null
                    || (request.status() != 0 && request.status() != 1)) throw new BadRequestException("Quyền hoặc trạng thái không hợp lệ.");
            WarehousePermission p = entityManager.find(WarehousePermission.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (p == null) throw new NotFoundException("Không tìm thấy phân quyền kho.");
            validateNode(warehouses.findById(p.getWarehouseId()).orElse(null), request.status() == 1);
            if (request.status() == 1 && users.findByIds(List.of(p.getUserId())).stream().noneMatch(User::active))
                throw new BadRequestException("Người dùng không tồn tại hoặc đã bị khóa.");
            p.setCanView(Boolean.TRUE.equals(request.canView()) || Boolean.TRUE.equals(request.canEdit()) ? 1 : 0);
            p.setCanEdit(Boolean.TRUE.equals(request.canEdit()) ? 1 : 0);
            p.setStatus(request.status());
            p.setUpdatedBy(CoreUtils.getUsername());
            p.setUpdatedAt(LocalDateTime.now(ZoneId.systemDefault()));
            permissions.saveAndFlush(p);
            return loadPanel(p.getWarehouseId());
        });
    }

    public void remove(Long id) {
        DataScopeContext.runUnscoped(() -> {
            WarehousePermission p = entityManager.find(WarehousePermission.class, id, LockModeType.PESSIMISTIC_WRITE);
            if (p == null) throw new NotFoundException("Không tìm thấy phân quyền kho.");
            permissions.delete(p);
            permissions.flush();
        });
    }

    private Map<String, User> directory(List<WarehousePermission> grants) {
        Map<String, User> result = new HashMap<>();
        List<String> ids = grants.stream().map(WarehousePermission::getUserId).distinct().toList();
        // Oracle giới hạn 1000 giá trị trong một IN.
        for (int i = 0; i < ids.size(); i += 500) users.findByIds(ids.subList(i, Math.min(i + 500, ids.size())))
                .forEach(u -> result.put(u.userId(), u));
        return result;
    }

    private List<Effective> effective(Long warehouseId, List<Warehouse> chain, List<WarehousePermission> grants, Map<String, User> directory) {
        if (chain.stream().anyMatch(w -> value(w.getStatus()) != 1)) return List.of();
        Map<Long, Warehouse> nodes = chain.stream().collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        Map<String, List<Source>> byUser = new LinkedHashMap<>();
        for (WarehousePermission p : grants) {
            User user = directory.get(p.getUserId());
            Warehouse source = nodes.get(p.getWarehouseId());
            if (value(p.getStatus()) != 1 || user == null || !user.active() || !isPermissionLevel(source.getWhLevel())) continue;
            boolean edit = value(p.getCanEdit()) == 1;
            boolean view = edit || value(p.getCanView()) == 1;
            if (view) {
                byUser.computeIfAbsent(p.getUserId(), k -> new ArrayList<>()).add(new Source(p.getId(), source.getId(),
                        source.getName(), source.getCode(), view, edit, !source.getId().equals(warehouseId)));
            }
        }
        return byUser.entrySet().stream().map(e -> new Effective(e.getKey(), directory.get(e.getKey()),
                e.getValue().stream().anyMatch(Source::canView), e.getValue().stream().anyMatch(Source::canEdit), e.getValue())).toList();
    }

    private Assignment assignment(WarehousePermission p, Map<String, User> directory) {
        User user = directory.getOrDefault(p.getUserId(), new User(p.getUserId(), null, p.getUserId(), "Người dùng không còn trong danh bạ", null, null, false));
        return new Assignment(p.getId(), p.getUserId(), p.getWarehouseId(), user, value(p.getCanView()) == 1,
                value(p.getCanEdit()) == 1, value(p.getStatus()), p.getCreatedBy(), p.getCreatedAt(), p.getUpdatedBy(), p.getUpdatedAt());
    }

    private List<Warehouse> ancestry(Long id, List<Warehouse> rows) {
        Map<Long, Warehouse> nodes = rows.stream().collect(Collectors.toMap(Warehouse::getId, Function.identity()));
        if (id == null || !nodes.containsKey(id)) throw new NotFoundException("Không tìm thấy kho.");
        List<Warehouse> chain = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        while (id != null) {
            if (!visited.add(id)) throw new BadRequestException("Cây kho có vòng lặp. Hãy kiểm tra Danh mục kho.");
            Warehouse node = nodes.get(id);
            if (node == null) throw new BadRequestException("Kho có cấp cha không tồn tại.");
            chain.add(node);
            id = node.getParentId();
        }
        return chain;
    }

    private void validateNode(Warehouse node, boolean activeRequired) {
        if (node == null) throw new NotFoundException("Không tìm thấy kho.");
        if (!isPermissionLevel(node.getWhLevel())) throw badLevel();
        if (activeRequired) {
            List<Warehouse> chain = ancestry(node.getId(), warehouses.findAllByOrderBySortOrderAscIdAsc());
            if (chain.stream().anyMatch(w -> value(w.getStatus()) != 1)) throw new BadRequestException("Kho hoặc cấp cha đã ngừng hiệu lực.");
        }
    }
    private BadRequestException badLevel() { return new BadRequestException("Chỉ gán quyền ở cấp Cục, Chi cục, Điểm kho hoặc Nhà kho."); }
    private static int value(Integer value) { return value == null ? 0 : value; }
    // Set.of(...).contains(null) ném NPE không message ⇒ 500 "Error occurred"; WH_LEVEL trên DB cho phép NULL.
    private static boolean isPermissionLevel(String level) { return level != null && LEVELS.contains(level); }
}
