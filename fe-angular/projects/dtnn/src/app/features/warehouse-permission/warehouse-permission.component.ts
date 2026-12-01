import { ChangeDetectionStrategy, Component, DestroyRef, computed, inject, OnInit, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { FormsModule } from '@angular/forms';
import {
  CDTNNTableModule, CmmButtonComponent, CmmCheckboxComponent,
  CmmDialogComponent, CmmSearchInputComponent, CmmToastComponent, CmmTreeComponent, ToastService,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { PermissionService } from '@core/services/permission.service';
import { SilentHttpError } from '@core/silent-error.interceptor';
import { formatDate } from '@utils/format-date';
import type { TreeNode } from 'primeng/api';
import { catchError, finalize, map, of, Subject, Subscription, switchMap, timer } from 'rxjs';
import type {
  PermissionTreeRow,
  PermissionWarehouseNode,
  WarehouseAssignment,
  WarehousePermissionPanel,
  WarehousePermissionUser,
} from './warehouse-permission.dto';
import { WarehousePermissionService } from './warehouse-permission.service';
import {
  escapeHtml,
  flattenPermissionTree,
  permissionChange,
  PERMISSION_LEVEL_ICONS,
  PERMISSION_LEVEL_LABELS,
} from './warehouse-permission.util';

@Component({
  selector: 'dtnn-warehouse-permission',
  standalone: true,
  imports: [TranslatePipe, FormsModule, CDTNNTableModule, CmmButtonComponent,
    CmmCheckboxComponent, CmmDialogComponent, CmmSearchInputComponent, CmmToastComponent, CmmTreeComponent],
  templateUrl: './warehouse-permission.component.html',
  styleUrl: './warehouse-permission.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class WarehousePermissionComponent implements OnInit {
  private readonly service = inject(WarehousePermissionService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly permission = inject(PermissionService);
  private readonly destroyRef = inject(DestroyRef);
  private panelSubscription?: Subscription;
  private treeSubscription?: Subscription;
  private readonly userRequests = new Subject<{ keyword: string; page: number; append: boolean } | null>();

  readonly nodes = signal<PermissionWarehouseNode[]>([]);
  readonly treeRows = computed(() => flattenPermissionTree(this.nodes()));
  readonly expanded = signal<Set<number>>(new Set());
  readonly selectedId = signal<number | null>(null);
  readonly selected = computed(() => this.treeRows().find((row) => row.node.id === this.selectedId()) ?? null);
  readonly coreTree = computed(() => {
    const rows = new Map(this.treeRows().map((row) => [row.node.id, row]));
    const selectable = !(this.busy() || this.pickerOpen() || this.removeTarget());
    const build = (nodes: PermissionWarehouseNode[]): TreeNode<PermissionTreeRow>[] => nodes.map((node) => ({
      key: String(node.id), label: node.name, data: rows.get(node.id), type: 'node',
      icon: `pi ${PERMISSION_LEVEL_ICONS[node.whLevel]}`, expanded: this.expanded().has(node.id),
      selectable, children: build(node.children),
    }));
    return build(this.nodes());
  });
  readonly coreSelection = computed(() => {
    const find = (nodes: TreeNode<PermissionTreeRow>[]): TreeNode<PermissionTreeRow> | null => {
      for (const node of nodes) {
        if (node.data?.node.id === this.selectedId()) { return node; }
        const child = find(node.children ?? []);
        if (child) { return child; }
      }
      return null;
    };
    return find(this.coreTree());
  });
  readonly directColumns: ColumnDefinition[][] = [[
    { index: 1, field: 'user.employeeCode', header: 'warehousePermission.employee' },
    { index: 2, field: 'user.fullName', header: 'warehousePermission.fullName' }, { index: 3, field: 'user.orgUnitName', header: 'warehousePermission.organization' },
    { index: 4, field: 'canView', header: 'warehousePermission.view' }, { index: 5, field: 'canEdit', header: 'warehousePermission.modify' },
    { index: 6, field: 'status', header: 'warehousePermission.status' },
    { index: 7, field: 'createdAt', header: 'warehousePermission.createdAt' }, { index: 8, field: 'createdBy', header: 'warehousePermission.createdBy' },
    { index: 9, field: 'remove', header: 'warehousePermission.remove' },
  ]];
  readonly panel = signal<WarehousePermissionPanel>({ direct: [], effective: [] });
  readonly assignedIds = computed(() => new Set(this.panel().direct.map((row) => row.userId)));
  readonly loadingTree = signal(false);
  readonly loadingPanel = signal(false);
  readonly busy = signal(false);
  readonly treeError = signal('');
  readonly panelError = signal('');
  readonly canManage = computed(() => this.permission.hasPermission('WAREHOUSE_PERMISSION_UPDATE'));
  readonly labels = PERMISSION_LEVEL_LABELS;
  readonly icons = PERMISSION_LEVEL_ICONS;

  readonly pickerOpen = signal(false);
  readonly pickerUsers = signal<WarehousePermissionUser[]>([]);
  readonly pickerLoading = signal(false);
  readonly pickerLoadingMore = signal(false);
  readonly pickerError = signal('');
  readonly pickerKeyword = signal('');
  readonly pickerPage = signal(1);
  readonly pickerTotal = signal(0);
  readonly pickerSelected = signal<Set<string>>(new Set());
  readonly removeTarget = signal<WarehouseAssignment | null>(null);
  /** Họ tên trong popup Gỡ — câu dịch in đậm qua `[innerHTML]` nên phải escape, tên đồng bộ về có thể chứa `<`/`&`. */
  readonly removeUserName = computed(() => {
    const user = this.removeTarget()?.user;
    return escapeHtml(user?.fullName || user?.username || '');
  });

  constructor() {
    this.userRequests
      .pipe(
        switchMap((request) => {
          if (!request) {
            this.pickerLoading.set(false);
            this.pickerLoadingMore.set(false);
            return of(null);
          }
          this.pickerLoading.set(!request.append);
          this.pickerLoadingMore.set(request.append);
          this.pickerError.set('');
          return timer(250).pipe(
            switchMap(() => this.service.users(request.keyword, request.page).pipe(
              // Carry the request through so only successful pages advance the scroll cursor.
              map((page) => ({ page, append: request.append })),
            )),
            catchError((error: unknown) => {
              this.pickerError.set(this.errorMessage(error, 'warehousePermission.usersLoadFailed'));
              return of(null);
            }),
            finalize(() => {
              this.pickerLoading.set(false);
              this.pickerLoadingMore.set(false);
            }),
          );
        }),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe((result) => {
        if (!(result && this.pickerOpen())) {
          return;
        }
        const { page, append } = result;
        const users = append ? [...this.pickerUsers(), ...page.content] : page.content;
        this.pickerUsers.set([...new Map(users.map((user) => [user.userId, user])).values()]);
        this.pickerPage.set(page.page);
        this.pickerTotal.set(page.totalElements);
      });
    this.destroyRef.onDestroy(() => {
      this.panelSubscription?.unsubscribe();
      this.treeSubscription?.unsubscribe();
    });
  }

  ngOnInit(): void {
    this.loadTree();
  }

  loadTree(): void {
    this.treeSubscription?.unsubscribe();
    this.loadingTree.set(true);
    this.treeError.set('');
    this.treeSubscription = this.service
      .tree()
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingTree.set(false)),
      )
      .subscribe({
        next: (nodes) => {
          this.nodes.set(nodes);
          if (!this.expanded().size && nodes.length) {
            this.expanded.set(new Set([nodes[0].id, ...(nodes[0].children[0] ? [nodes[0].children[0].id] : [])]));
          }
          if (!this.selected()) {
            this.panelSubscription?.unsubscribe();
            this.selectedId.set(null);
            this.panel.set({ direct: [], effective: [] });
            if (nodes[0]) {
              this.selectNode(nodes[0].id);
            }
          }
        },
        error: (error: unknown) => this.treeError.set(this.errorMessage(error, 'warehousePermission.treeLoadFailed')),
      });
  }

  toggleNode(id: number): void {
    const next = new Set(this.expanded());
    if (next.has(id)) {
      next.delete(id);
    } else {
      next.add(id);
    }
    this.expanded.set(next);
  }

  retainTreeSelection(): void {
    // Bấm lại nút đang chọn vẫn giữ bảng phân quyền và dấu chọn trên cây.
    this.expanded.set(new Set(this.expanded()));
  }

  selectNode(id: number): void {
    if (this.busy() || this.pickerOpen() || this.removeTarget()) {
      return;
    }
    this.selectedId.set(id);
    this.loadPanel(id);
  }

  loadPanel(id = this.selectedId()): void {
    this.panelSubscription?.unsubscribe();
    this.panel.set({ direct: [], effective: [] });
    this.panelError.set('');
    if (id === null) {
      return;
    }
    this.loadingPanel.set(true);
    this.panelSubscription = this.service
      .panel(id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.loadingPanel.set(false)),
      )
      .subscribe({
        next: (panel) => {
          if (this.selectedId() === id) {
            this.panel.set(panel);
          }
        },
        error: (error: unknown) =>
          this.panelError.set(this.errorMessage(error, 'warehousePermission.panelLoadFailed')),
      });
  }

  openPicker(): void {
    if (!(this.canManage() && this.selected()?.usable) || this.loadingPanel() || this.panelError() || this.busy()) {
      return;
    }
    this.pickerSelected.set(new Set());
    this.pickerUsers.set([]);
    this.pickerTotal.set(0);
    this.pickerKeyword.set('');
    this.pickerOpen.set(true);
    this.searchUsers('', 1);
  }

  closePicker(): void {
    if (this.busy()) {
      return;
    }
    this.pickerOpen.set(false);
    this.userRequests.next(null);
  }

  searchUsers(keyword = this.pickerKeyword(), page = 1): void {
    this.pickerKeyword.set(keyword);
    this.pickerPage.set(page);
    this.pickerUsers.set([]);
    this.pickerLoading.set(true);
    this.userRequests.next({ keyword: keyword.trim(), page, append: false });
  }

  onPickerScroll(event: Event): void {
    const list = event.target as HTMLElement;
    if (list.scrollHeight - list.scrollTop - list.clientHeight <= 64 && !this.pickerError()) {
      this.loadMoreUsers();
    }
  }

  retryUsers(): void {
    if (this.pickerUsers().length) {
      this.loadMoreUsers();
    } else {
      this.searchUsers();
    }
  }

  loadMoreUsers(): void {
    if (!this.pickerOpen() || this.busy() || this.pickerLoading() || this.pickerLoadingMore()
      || this.pickerUsers().length >= this.pickerTotal()) { return; }
    this.pickerLoadingMore.set(true);
    this.userRequests.next({ keyword: this.pickerKeyword().trim(), page: this.pickerPage() + 1, append: true });
  }

  selectUser(user: WarehousePermissionUser, checked: boolean): void {
    if (!(user.active && user.userId) || this.assignedIds().has(user.userId) || this.busy()) {
      return;
    }
    const next = new Set(this.pickerSelected());
    if (checked && next.size >= 100) {
      this.toast.error(this.translate.instant('warehousePermission.selectionLimit'));
      return;
    }
    if (checked) {
      next.add(user.userId);
    } else {
      next.delete(user.userId);
    }
    this.pickerSelected.set(next);
  }

  addUsers(): void {
    const id = this.selectedId();
    const ids = [...this.pickerSelected()];
    if (
      id === null ||
      this.busy() ||
      !this.canManage() ||
      this.loadingPanel() ||
      !this.selected()?.usable
    ) {
      return;
    }
    if (!ids.length) {
      this.toast.error(this.translate.instant('warehousePermission.noneSelected'), undefined,
        { key: 'warehouse-user-picker', life: 4000 });
      return;
    }
    this.busy.set(true);
    this.service
      .add(id, ids)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({
        next: (panel) => {
          this.panel.set(panel);
          this.pickerOpen.set(false);
          this.userRequests.next(null);
          this.toast.success(this.translate.instant('warehousePermission.usersAdded', { count: ids.length }));
          this.loadTree();
        },
        error: (error: unknown) => {
          this.showError(error, 'warehousePermission.addFailed');
          this.loadPanel(id);
        },
      });
  }

  changePermission(row: WarehouseAssignment, field: 'canView' | 'canEdit' | 'status', checked: boolean,
    checkbox: CmmCheckboxComponent): void {
    const update = permissionChange(row, field, checked);
    // Core phát onChange trước khi checkbox bên trong cập nhật xong. Khôi phục
    // ở lượt tiếp theo để giữ giá trị đã lưu cả khi yêu cầu thất bại.
    setTimeout(() => {
      if (this.destroyRef.destroyed) { return; }
      const stored = this.panel().direct.find((item) => item.id === row.id) ?? row;
      checkbox.writeValue(field === 'status' ? stored.status === 1 : stored[field]);
    });
    if (this.busy() || !this.canManage() || (field !== 'status' && !this.selected()?.usable)) {
      return;
    }
    this.busy.set(true);
    this.service
      .update(row.id, update)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({
        next: (panel) => {
          this.panel.set(panel);
          this.toast.success(this.translate.instant('warehousePermission.updated'));
        },
        error: (error: unknown) => this.showError(error, 'warehousePermission.updateFailed'),
      });
  }

  confirmRemove(): void {
    const row = this.removeTarget();
    if (!row || this.busy() || !this.canManage()) {
      return;
    }
    this.busy.set(true);
    this.service
      .remove(row.id)
      .pipe(
        takeUntilDestroyed(this.destroyRef),
        finalize(() => this.busy.set(false)),
      )
      .subscribe({
        next: () => {
          this.removeTarget.set(null);
          this.loadPanel();
          this.loadTree();
          this.toast.success(this.translate.instant('warehousePermission.removed'));
        },
        error: (error: unknown) => this.showError(error, 'warehousePermission.removeFailed'),
      });
  }

  formatCreatedAt(value: string | null): string {
    return formatDate(value) || '—';
  }

  private showError(error: unknown, fallback: string): void {
    this.toast.error(this.translate.instant(this.errorMessage(error, fallback)));
  }

  private errorMessage(error: unknown, fallback: string): string {
    const response = (error instanceof SilentHttpError ? error.response : error) as {
      status?: number;
      error?: { detail?: string; message?: string };
    } | null;
    if (response?.status === 403) {
      return 'warehousePermission.forbidden';
    }
    if (response?.status === 401) {
      return 'warehousePermission.sessionExpired';
    }
    return response?.error?.detail || response?.error?.message || fallback;
  }
}
