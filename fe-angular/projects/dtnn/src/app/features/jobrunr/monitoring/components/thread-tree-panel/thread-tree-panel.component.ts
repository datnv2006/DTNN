import { CommonModule } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, TemplateRef, ViewChild, computed, inject } from '@angular/core';
import {
  CDTNNTableModule,
  CdtnnTableTreeOptions,
  CmmButtonComponent,
  CmmHeadingDirective,
  ColumnDefinition,
  CommonDialogService,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateModule } from '@ngx-translate/core';
import { TooltipModule } from 'primeng/tooltip';
import type { IAddHostRequest, IProcess, ISchedulingEntity } from '../../dto/monitoring.dto';
import { MonitoringFacade } from '../../monitoring.facade';
import { AddHostDialogComponent } from '../add-host-dialog/add-host-dialog.component';
import { ScheduleJobDialogComponent } from '../schedule-job-dialog/schedule-job-dialog.component';

/** 4 thao tác hàng — thứ tự khớp `getRowActions()`, kéo hết ra ngoài (không rơi vào ⋮). */
const ROW_ACTION_INLINE_KEYS: string[] = ['enqueue', 'recurring', 'schedule', 'delete'];

/**
 * Cột bảng cây tiến trình (`cdtnn-table` chế độ cây — `props.tree`).
 *
 *  - Cột `name` là cột cây (`treeColumn`): core vẽ thụt lề + nút thu/mở.
 *  - Cột Thao tác là cột CUỐI, `isFrozen` ghim mép phải (Rule §11.1) — popup chọn cột nâng cao
 *    (`props.columnToggleAdvanced`) tự xếp nó vào nhóm "Cố định bên phải", các cột còn lại "Chưa ghim".
 *  - Cột Trạng thái chỉ có icon (đã có tooltip riêng) nên tắt tooltip ô của core.
 */
const THREAD_TREE_COLUMNS = (
  nameTemplate: TemplateRef<unknown>,
  statusTemplate: TemplateRef<unknown>,
  nextRunTemplate: TemplateRef<unknown>,
  actionTemplate: TemplateRef<unknown>,
): ColumnDefinition[][] => [
  [
    {
      header: 'monitoring.tree.column.name',
      field: 'name',
      width: '220px',
      treeColumn: true,
      customTemplate: nameTemplate,
      index: 1,
    },
    {
      header: 'monitoring.tree.column.status',
      field: 'status',
      width: '90px',
      showTooltip: false,
      customTemplate: statusTemplate,
      tdClassName: 'text-center',
      thClassName: 'text-center',
      index: 2,
    },
    {
      header: 'monitoring.tree.column.nextRun',
      field: 'nextRun',
      width: '130px',
      customTemplate: nextRunTemplate,
      index: 3,
    },
    {
      // Không khai `width`: core tự co theo số nút thật của cột Thao tác.
      header: 'monitoring.tree.column.actions',
      field: 'actions',
      isFrozen: true,
      alignFrozen: 'right',
      customTemplate: actionTemplate,
      index: 4,
    },
  ],
];

@Component({
  selector: 'cdtnn-thread-tree-panel',
  standalone: true,
  imports: [
    CommonModule,
    TranslateModule,
    TooltipModule,
    CDTNNTableModule,
    CmmButtonComponent,
    CmmHeadingDirective,
    RowActionsComponent,
  ],
  templateUrl: './thread-tree-panel.component.html',
  styleUrl: './thread-tree-panel.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ThreadTreePanelComponent implements OnInit {
  readonly facade = inject(MonitoringFacade);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly dialogService = inject(CommonDialogService);

  @ViewChild('nameColTemplate', { static: true }) nameColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('nextRunColTemplate', { static: true }) nextRunColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  columns: ColumnDefinition[][] = [];

  /** Cây mặc định đóng hết (như bản tự dựng cũ), con nằm ở `children`, khoá node là `id`. */
  readonly treeOptions: CdtnnTableTreeOptions = { childrenField: 'children', idField: 'id', defaultExpandLevel: 0 };

  readonly defaultPageSize = 20;
  readonly pageSizeOptions = [10, 20, 50, 100];

  /** Nền dòng tiến trình đang chọn — `cdtnn-table` gắn lên `<tr>` khi `rowHighlightCondition` đúng. */
  readonly selectedRowStyle = { 'background-color': 'var(--p-primary-50)' };

  /**
   * Hàm nhận diện dòng đang chọn. Trả hàm MỚI mỗi khi `selectedThread` đổi để object `props` của bảng
   * đổi tham chiếu — `cdtnn-table` (OnPush) nhờ đó vẽ lại màu dòng chọn.
   */
  readonly isSelectedRow = computed(() => {
    const selectedId = this.facade.selectedThread()?.id;
    return (row: IProcess): boolean => !!selectedId && row.id === selectedId;
  });

  /** Dựng cột khi các template cột đã sẵn sàng (`static: true`). */
  ngOnInit(): void {
    this.columns = THREAD_TREE_COLUMNS(
      this.nameColTemplate,
      this.statusColTemplate,
      this.nextRunColTemplate,
      this.actionColTemplate,
    );
  }

  /** Tiến trình đang hiệu lực (STATUS = 1); backend có thể trả số hoặc chuỗi. */
  isActiveThread(node: IProcess): boolean {
    return Number(node.status) === 1;
  }

  handleSelectThread(thread: IProcess): void {
    if (thread.type === 'THREAD') {
      this.facade.selectThread(thread);
    }
  }

  openAddHostDialog(): void {
    this.dialogService
      .openDialog(AddHostDialogComponent, undefined, { width: '480px' })
      .subscribe((result) => {
        const payload = result as IAddHostRequest | null;
        if (payload) {
          this.facade.addHost(payload);
        }
      });
  }

  handleOpenSchedule(thread: IProcess): void {
    this.dialogService
      .openDialog(ScheduleJobDialogComponent, { thread }, { width: '480px' })
      .subscribe((result) => {
        const entity = result as ISchedulingEntity | null;
        if (entity) {
          this.facade.scheduleJob(entity);
        }
      });
  }

  /** Danh sách thao tác của một dòng cây — dùng cho `cdtnn-row-actions` (cột Thao tác). */
  readonly rowActionInlineKeys = ROW_ACTION_INLINE_KEYS;

  /**
   * Mảng thao tác theo (loại nút, bị khoá) — chỉ 4 tổ hợp nên dựng 1 lần rồi dùng lại.
   * `cdtnn-row-actions` so THAM CHIẾU `menuItems` để quyết định dựng lại menu; trả mảng mới mỗi lượt
   * change detection là nó dựng lại liên tục (xem ghi chú lỗi 15/09 trong row-actions.component.ts).
   */
  private readonly rowActionsCache = new Map<string, RowActionMenuItem[]>();

  getRowActions(node: IProcess): RowActionMenuItem[] {
    const disabled = node.status === 0 || node.status === '0';
    const cacheKey = `${node.type === 'THREAD' ? 'THREAD' : 'GROUP'}|${disabled}`;
    const cached = this.rowActionsCache.get(cacheKey);
    if (cached) {
      return cached;
    }
    const items: RowActionMenuItem[] = [
      {
        labelKey: node.type === 'THREAD' ? 'monitoring.button.runOnce' : 'monitoring.button.runAllProcesses',
        icon: 'pi pi-bolt',
        disabled,
        action: 'enqueue',
      },
      {
        labelKey: 'monitoring.button.recurringJob',
        icon: 'pi pi-refresh',
        disabled,
        action: 'recurring',
      },
    ];
    if (node.type === 'THREAD') {
      items.push({
        labelKey: 'monitoring.button.schedulingJob',
        icon: 'pi pi-calendar',
        disabled,
        action: 'schedule',
      });
    }
    items.push({
      labelKey: 'monitoring.button.deleteJob',
      icon: 'pi pi-ban',
      disabled,
      action: 'delete',
    });
    this.rowActionsCache.set(cacheKey, items);
    return items;
  }

  handleRowAction(action: string, node: IProcess): void {
    switch (action) {
      case 'enqueue':
        this.handleEnqueue(node);
        break;
      case 'recurring':
        this.handleRecurring(node);
        break;
      case 'schedule':
        this.handleOpenSchedule(node);
        break;
      case 'delete':
        this.handleDelete(node);
        break;
    }
  }

  handleEnqueue(entity: IProcess): void {
    this.feedback.confirm({
      titleKey: 'monitoring.message.confirmActionTitle',
      descriptionKey:
        entity.type === 'THREAD'
          ? 'monitoring.message.runOnceConfirmMsg'
          : 'monitoring.message.runAllProcessesConfirmMsg',
      btnConfirmLabel: 'common.confirm',
      btnCancelLabel: 'common.cancel',
      onConfirm: () => {
        this.facade.enqueueJob(entity);
      },
    });
  }

  handleRecurring(entity: IProcess): void {
    this.feedback.confirm({
      titleKey: 'monitoring.message.confirmActionTitle',
      descriptionKey: 'monitoring.message.recurringConfirmMsg',
      btnConfirmLabel: 'common.confirm',
      btnCancelLabel: 'common.cancel',
      onConfirm: () => {
        this.facade.recurringJob(entity);
      },
    });
  }

  handleDelete(entity: IProcess): void {
    this.feedback.confirm({
      titleKey: 'monitoring.message.deleteJobTitle',
      descriptionKey: 'monitoring.message.deleteJobConfirmMsg',
      btnConfirmLabel: 'common.delete',
      btnCancelLabel: 'common.cancel',
      onConfirm: () => {
        this.facade.deleteEntityJob(entity);
      },
    });
  }
}
