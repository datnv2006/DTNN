import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  inject,
  OnDestroy,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { TooltipModule } from 'primeng/tooltip';
import { ThreadGroupTreeComponent } from '../../components/thread-group-tree/thread-group-tree.component';
import { THREAD_MANAGEMENT_STATUS } from '../../constants/thread-management.const';
import type { ThreadGroupNode, ThreadGroupSaveRequest, ThreadProcess } from '../../dto/thread-management.dto';
import { ThreadManagementFacade } from '../../thread-management.facade';
import { THREAD_MANAGEMENT_LIST_COLUMNS } from './thread-management-page.const';

/** Thao tác phụ trong menu ⋮ — mảng hằng để `cdtnn-row-actions` không dựng lại menu mỗi lượt. */
const ROW_MENU_ITEMS: RowActionMenuItem[] = [{ labelKey: 'common.copy', icon: 'pi pi-copy', action: 'copy' }];

@Component({
  selector: 'cdtnn-thread-management-page',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    TranslatePipe,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmSearchInputComponent,
    TooltipModule,
    CDTNNTableModule,
    StatusBadgeDirective,
    RowActionsComponent,
    ThreadGroupTreeComponent,
  ],
  templateUrl: './thread-management-page.component.html',
  styleUrl: './thread-management-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThreadManagementPageComponent implements OnInit, OnDestroy {
  readonly facade = inject(ThreadManagementFacade);
  private readonly translate = inject(TranslateService);
  readonly rowMenuItems = ROW_MENU_ITEMS;

  @ViewChild('nameColTemplate', { static: true }) nameColTemplate!: TemplateRef<unknown>;
  @ViewChild('scheduleColTemplate', { static: true }) scheduleColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('createdUserColTemplate', { static: true }) createdUserColTemplate!: TemplateRef<unknown>;
  @ViewChild('updatedUserColTemplate', { static: true }) updatedUserColTemplate!: TemplateRef<unknown>;
  @ViewChild('shedLockColTemplate', { static: true }) shedLockColTemplate!: TemplateRef<unknown>;
  @ViewChild('autoStartColTemplate', { static: true }) autoStartColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly activeStatus = THREAD_MANAGEMENT_STATUS.active;
  readonly keyword = signal('');
  readonly sortState = signal<{ field: string | null; order: 'asc' | 'desc' | null }>({
    field: null,
    order: null,
  });
  /** Ẩn/hiện cột do nút chọn cột của cdtnn-table lo (bật mặc định trong core). */
  readonly columnDefinitions = signal<ColumnDefinition[][]>([]);
  readonly filteredProcesses = computed(() => {
    const query = this.keyword().trim().toLowerCase();
    let result = this.facade.list();
    if (query) {
      result = result.filter((process) =>
        [
          process.id,
          process.name,
          process.className,
          process.scheduleValue,
          process.scheduleType,
          process.createdUser,
          process.updatedUser,
          process.shedLock,
          process.autoStart,
        ].some((value) =>
          String(value ?? '')
            .toLowerCase()
            .includes(query),
        ),
      );
    }

    const { field, order } = this.sortState();
    if (field && order) {
      // field luôn là tên thuộc tính của ThreadProcess (lấy từ headerTemplates của cột)
      const key = field as keyof ThreadProcess;
      result = [...result].sort((a, b) => this.compareSortValues(a[key], b[key], order));
    }

    // STT do cdtnn-table tự đánh theo thứ tự hàng đang hiển thị (props.isShowOrder)
    return result;
  });

  private compareSortValues(valA: unknown, valB: unknown, order: 'asc' | 'desc'): number {
    if (valA == null && valB == null) {
      return 0;
    }
    if (valA == null) {
      return order === 'asc' ? 1 : -1;
    }
    if (valB == null) {
      return order === 'asc' ? -1 : 1;
    }

    let cmp = 0;
    if (typeof valA === 'number' && typeof valB === 'number') {
      cmp = valA - valB;
    } else {
      cmp = this.toSortText(valA).localeCompare(this.toSortText(valB), this.translate.currentLang || 'vi', {
        numeric: true,
      });
    }
    return order === 'asc' ? cmp : -cmp;
  }

  /** Chuỗi dùng để so sánh khi sắp xếp; giá trị không phải chuỗi/số/boolean đổi sang JSON. */
  private toSortText(value: unknown): string {
    if (typeof value === 'string') {
      return value;
    }
    if (typeof value === 'number' || typeof value === 'boolean') {
      return String(value);
    }
    return JSON.stringify(value) ?? '';
  }

  /**
   * Sự kiện sắp xếp của `cdtnn-table` (bấm tiêu đề cột). `props.lazy = true` nên bảng KHÔNG tự
   * sắp xếp — thứ tự do `filteredProcesses` quyết (so sánh theo ngôn ngữ, số tự nhiên).
   */
  handleTableSort(event: { field?: string; order?: number }): void {
    const { field, order } = event;
    this.sortState.set(field && order ? { field, order: order > 0 ? 'asc' : 'desc' } : { field: null, order: null });
  }

  ngOnInit(): void {
    this.columnDefinitions.set(
      THREAD_MANAGEMENT_LIST_COLUMNS({
        nameTemplate: this.nameColTemplate,
        scheduleTemplate: this.scheduleColTemplate,
        statusTemplate: this.statusColTemplate,
        createdUserTemplate: this.createdUserColTemplate,
        updatedUserTemplate: this.updatedUserColTemplate,
        shedLockTemplate: this.shedLockColTemplate,
        autoStartTemplate: this.autoStartColTemplate,
        actionTemplate: this.actionColTemplate,
      }),
    );
    this.facade.init();
  }

  ngOnDestroy(): void {
    this.facade.destroy();
  }

  handleSelectGroup(node: ThreadGroupNode): void {
    this.facade.selectGroup(node);
  }

  handleSaveGroup(request: ThreadGroupSaveRequest): void {
    this.facade.saveGroup(request);
  }

  handleDeleteGroup(node: ThreadGroupNode): void {
    this.facade.confirmDeleteGroup(node);
  }

  handleAddProcess(): void {
    this.facade.openProcessDialog('create');
  }

  handleSearch(value: string): void {
    this.keyword.set(value);
  }

  handleViewProcess(row: ThreadProcess): void {
    this.facade.openProcessDialog('view', row);
  }

  handleEditProcess(row: ThreadProcess): void {
    this.facade.openProcessDialog('edit', row);
  }

  handleCopyProcess(row: ThreadProcess): void {
    this.facade.openProcessDialog('create', { ...row, id: null });
  }

  handleDeleteProcess(row: ThreadProcess): void {
    this.facade.confirmDeleteProcess(row);
  }

  handleMenuAction(action: string, row: ThreadProcess): void {
    if (action === 'copy') {
      this.handleCopyProcess(row);
    }
  }

  isInactive(row: ThreadProcess): boolean {
    return String(row.status) !== this.activeStatus;
  }

  isActiveStatus(value: unknown): boolean {
    return String(value) === this.activeStatus;
  }

  isEnabledFlag(value: unknown): boolean {
    return value === true || value === 1 || String(value) === '1' || String(value).toLowerCase() === 'true';
  }
}
