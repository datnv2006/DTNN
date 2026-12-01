package com.fis.category.service;

import com.fis.category.dto.WarehousePermissionDto.*;
import com.fis.category.entity.Warehouse;
import com.fis.category.entity.WarehousePermission;
import com.fis.category.repository.WarehousePermissionRepository;
import com.fis.category.repository.WarehousePermissionUserReader;
import com.fis.category.repository.WarehouseRepository;
import com.fis.core.exception.BadRequestException;
import com.fis.core.exception.NotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WarehousePermissionServiceTest {
    @Mock WarehousePermissionRepository permissions;
    @Mock WarehouseRepository warehouses;
    @Mock WarehousePermissionUserReader users;
    @Mock EntityManager em;
    WarehousePermissionService service;
    List<Warehouse> tree;
    final User an = new User("uuid-an", "CB001", "an", "Nguyễn Văn An", "Chi cục I", "Thủ kho", true);
    final User binh = new User("uuid-binh", "CB002", "binh", "Trần Thị Bình", "Chi cục II", "Kế toán", true);

    @BeforeEach void setup() {
        service = new WarehousePermissionService(permissions, warehouses, users, em);
        tree = List.of(node(1L, null, "DEPT"), node(2L, 1L, "BRANCH"), node(3L, 2L, "SITE"),
                node(4L, 3L, "BUILDING"), node(5L, 4L, "COMPARTMENT"), node(6L, 5L, "LOT"), node(7L, 1L, "BRANCH"));
        lenient().when(warehouses.findAllByOrderBySortOrderAscIdAsc()).thenReturn(tree);
        lenient().when(users.findByIds(anyCollection())).thenAnswer(inv -> {
            Collection<String> ids = inv.getArgument(0);
            return List.of(an, binh).stream().filter(u -> ids.contains(u.userId())).toList();
        });
    }
    static Warehouse node(Long id, Long parent, String level) {
        return Warehouse.builder().id(id).parentId(parent).code("K" + id).name("Kho " + id).whLevel(level).status(1).build();
    }
    static WarehousePermission grant(Long id, String userId, Long warehouse, int view, int edit, int status) {
        return WarehousePermission.builder().id(id).userId(userId).warehouseId(warehouse).canView(view).canEdit(edit).status(status).build();
    }

    @Test void treeStopsAtBuildingAndCountsOnlyDirectAssignments() {
        var rootCount = mock(WarehousePermissionRepository.Count.class);
        var buildingCount = mock(WarehousePermissionRepository.Count.class);
        when(rootCount.getWarehouseId()).thenReturn(1L);
        when(rootCount.getAssignedCount()).thenReturn(1L);
        when(buildingCount.getWarehouseId()).thenReturn(4L);
        when(buildingCount.getAssignedCount()).thenReturn(1L);
        when(permissions.countDirectByWarehouse()).thenReturn(List.of(rootCount, buildingCount));
        Node root = service.tree().getFirst();
        assertThat(root.assignedCount()).isEqualTo(1);
        Node building = root.children().getFirst().children().getFirst().children().getFirst();
        assertThat(building.whLevel()).isEqualTo("BUILDING");
        assertThat(building.children()).isEmpty();
        assertThat(building.assignedCount()).isEqualTo(1);
    }
    @Test void mergesGrantsFromAllAncestorsButKeepsOnlyDirectRowsEditable() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(List.of(4L, 3L, 2L, 1L))).thenReturn(List.of(
                grant(1L, an.userId(), 1L, 1, 0, 1), grant(2L, an.userId(), 2L, 1, 1, 1), grant(3L, an.userId(), 4L, 0, 0, 1)));
        Panel panel = service.panel(4L);
        assertThat(panel.direct()).extracting(Assignment::id).containsExactly(3L);
        Effective effective = panel.effective().getFirst();
        assertThat(effective.canView()).isTrue();
        assertThat(effective.canEdit()).isTrue();
        assertThat(effective.sources()).hasSize(2).allMatch(Source::inherited);
    }
    @Test void lockedPermissionDoesNotContributeButOtherGrantsRemain() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(
                grant(1L, an.userId(), 1L, 1, 0, 1), grant(2L, an.userId(), 2L, 1, 1, 0)));
        Effective effective = service.resolve(4L, an.userId());
        assertThat(effective.canView()).isTrue();
        assertThat(effective.canEdit()).isFalse();
        assertThat(effective.sources()).extracting(Source::permissionId).containsExactly(1L);
    }
    @Test void removedDirectGrantStillResolvesInheritedPermission() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(grant(1L, an.userId(), 1L, 1, 1, 1)));
        Effective effective = service.resolve(4L, an.userId());
        assertThat(effective.canEdit()).isTrue();
        assertThat(service.panel(4L).direct()).isEmpty();
    }
    @Test void resolutionAlsoCoversCompartmentAndLot() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(List.of(6L, 5L, 4L, 3L, 2L, 1L)))
                .thenReturn(List.of(grant(1L, an.userId(), 4L, 1, 1, 1)));
        assertThat(service.resolve(6L, an.userId()).canEdit()).isTrue();
    }
    @Test void unrelatedBranchIsNotInThePermissionQuery() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(List.of(7L, 1L))).thenReturn(List.of());
        assertThat(service.resolve(7L, an.userId()).canView()).isFalse();
        verify(permissions).findByWarehouseIdInOrderByIdAsc(List.of(7L, 1L));
    }
    @Test void missingOrInactiveUserHasNoEffectivePermission() {
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(grant(1L, an.userId(), 1L, 1, 1, 1)));
        when(users.findByIds(anyCollection())).thenReturn(List.of(new User(an.userId(), "CB001", "an", "An", null, null, false)));
        assertThat(service.resolve(4L, an.userId()).canView()).isFalse();
        when(users.findByIds(anyCollection())).thenReturn(List.of());
        assertThat(service.resolve(4L, an.userId()).canView()).isFalse();
    }
    @Test void inactiveAncestorDisablesAllEffectiveGrants() {
        tree.get(1).setStatus(0);
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(grant(1L, an.userId(), 4L, 1, 1, 1)));
        assertThat(service.resolve(4L, an.userId()).canEdit()).isFalse();
    }
    @Test void detectsCyclesAndOrphanedParents() {
        tree.getFirst().setParentId(4L);
        assertThatThrownBy(() -> service.tree()).isInstanceOf(BadRequestException.class).hasMessageContaining("vòng lặp");
        tree.getFirst().setParentId(99L);
        assertThatThrownBy(() -> service.panel(4L)).isInstanceOf(BadRequestException.class).hasMessageContaining("không tồn tại");
    }
    @Test void nullLevelWarehouseIsSkippedInsteadOfFailingTheTree() {
        List<Warehouse> rows = new ArrayList<>(tree);
        rows.add(node(8L, null, null));
        when(warehouses.findAllByOrderBySortOrderAscIdAsc()).thenReturn(rows);
        assertThat(service.tree()).extracting(Node::id).containsExactly(1L);
        assertThatThrownBy(() -> service.panel(8L)).isInstanceOf(BadRequestException.class).hasMessageContaining("Chỉ gán quyền");
        when(em.find(Warehouse.class, 8L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(rows.getLast());
        var invalidInput8 = new Add(List.of(an.userId()));
        assertThatThrownBy(() -> service.add(8L, invalidInput8)).isInstanceOf(BadRequestException.class);
        verify(permissions, never()).saveAllAndFlush(any());
    }
    @Test void nodeUnderNullLevelParentBecomesRootInsteadOfFailingTheTree() {
        List<Warehouse> rows = new ArrayList<>(tree);
        rows.add(node(8L, null, null));
        rows.add(node(9L, 8L, "BUILDING"));
        when(warehouses.findAllByOrderBySortOrderAscIdAsc()).thenReturn(rows);
        assertThat(service.tree()).extracting(Node::id).containsExactly(1L, 9L);
    }
    @Test void rejectsUnknownWarehouse() {
        assertThatThrownBy(() -> service.panel(99L)).isInstanceOf(NotFoundException.class);
    }
    @Test void refusesAssignmentToCompartment() {
        when(em.find(Warehouse.class, 5L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(tree.get(4));
        var invalidInput1 = new Add(List.of(an.userId()));
        assertThatThrownBy(() -> service.add(5L, invalidInput1)).isInstanceOf(BadRequestException.class);
        verify(permissions, never()).saveAllAndFlush(any());
    }
    @Test void addValidatesTheWholeBatchBeforeWritingAndUsesDefaultFlags() {
        when(em.find(Warehouse.class, 4L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(tree.get(3));
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of());
        service.add(4L, new Add(List.of(an.userId(), binh.userId(), an.userId())));
        @SuppressWarnings("unchecked") ArgumentCaptor<List<WarehousePermission>> captured = ArgumentCaptor.forClass(List.class);
        verify(permissions).saveAllAndFlush(captured.capture());
        assertThat(captured.getValue()).hasSize(2).allSatisfy(p -> {
            assertThat(p.getCanView()).isEqualTo(1);
            assertThat(p.getCanEdit()).isZero();
            assertThat(p.getStatus()).isEqualTo(1);
            assertThat(p.getCreatedAt()).isNotNull();
        });
    }
    @Test void addRejectsDuplicatesIncludingLockedAssignments() {
        when(em.find(Warehouse.class, 4L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(tree.get(3));
        when(permissions.findByWarehouseIdInOrderByIdAsc(List.of(4L))).thenReturn(List.of(grant(1L, an.userId(), 4L, 1, 0, 0)));
        var invalidInput2 = new Add(List.of(an.userId(), binh.userId()));
        assertThatThrownBy(() -> service.add(4L, invalidInput2)).isInstanceOf(BadRequestException.class).hasMessageContaining("đã được gán");
        verify(permissions, never()).saveAllAndFlush(any());
    }
    @Test void addRejectsUnknownUserAndDoesNotPartiallySave() {
        when(em.find(Warehouse.class, 4L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(tree.get(3));
        var invalidInput3 = new Add(List.of(an.userId(), "unknown"));
        assertThatThrownBy(() -> service.add(4L, invalidInput3)).isInstanceOf(BadRequestException.class);
        verify(permissions, never()).saveAllAndFlush(any());
    }
    @Test void addRejectsInactiveAncestorAndEmptySelection() {
        var invalidInput4 = new Add(List.of());
        assertThatThrownBy(() -> service.add(4L, invalidInput4)).isInstanceOf(BadRequestException.class);
        when(em.find(Warehouse.class, 4L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(tree.get(3));
        tree.getFirst().setStatus(0);
        var invalidInput5 = new Add(List.of(an.userId()));
        assertThatThrownBy(() -> service.add(4L, invalidInput5)).isInstanceOf(BadRequestException.class);
    }
    @Test void editImpliesViewAndRejectsInvalidStatus() {
        var p = grant(1L, an.userId(), 4L, 0, 0, 1);
        when(em.find(WarehousePermission.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(p);
        when(warehouses.findById(4L)).thenReturn(Optional.of(tree.get(3)));
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(p));
        service.update(1L, new Update(false, true, 1));
        assertThat(p.getCanView()).isEqualTo(1);
        assertThat(p.getCanEdit()).isEqualTo(1);
        assertThat(p.getUpdatedAt()).isNotNull();
        service.update(1L, new Update(false, false, 1));
        assertThat(p.getCanEdit()).isZero();
        assertThat(p.getCanView()).isZero();
        var invalidInput6 = new Update(true, false, 2);
        assertThatThrownBy(() -> service.update(1L, invalidInput6)).isInstanceOf(BadRequestException.class);
    }
    @Test void canLockButCannotReactivateAnInactiveUser() {
        var p = grant(1L, "deleted", 4L, 1, 1, 1);
        when(em.find(WarehousePermission.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(p);
        when(warehouses.findById(4L)).thenReturn(Optional.of(tree.get(3)));
        when(permissions.findByWarehouseIdInOrderByIdAsc(anyCollection())).thenReturn(List.of(p));
        service.update(1L, new Update(true, true, 0));
        assertThat(p.getStatus()).isZero();
        var invalidInput7 = new Update(true, true, 1);
        assertThatThrownBy(() -> service.update(1L, invalidInput7)).isInstanceOf(BadRequestException.class);
    }
    @Test void removeDeletesOnlyTheRequestedAssignment() {
        var p = grant(1L, an.userId(), 4L, 1, 1, 1);
        when(em.find(WarehousePermission.class, 1L, LockModeType.PESSIMISTIC_WRITE)).thenReturn(p);
        service.remove(1L);
        verify(permissions).delete(p);
        verify(permissions).flush();
        verify(permissions, never()).deleteAll();
    }
}
