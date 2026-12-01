import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  computed,
  DestroyRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import {
  buildStatusOptions,
  handleReportSearchInput,
  REPORT_FUNCTION_CODE,
  REPORT_PAGE_SIZE_OPTIONS,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { REPORT_CONFIG_MAX_LENGTH } from '../../constants/report-management.const';
import { ReportConfig } from '../../dto/report-config.dto';
import { ReportManagementFacade } from '../../report-management.facade';
import { REPORT_MANAGEMENT_LIST_COLUMNS } from './report-management-list.const';

/** Định danh các mục trong menu ⋮ của một dòng. */
const MENU_ACTION = {
  PARAMETERS: 'parameters',
  CLONE: 'clone',
} as const;

@Component({
  selector: 'cdtnn-report-management-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    HasPermissionDirective,
    RowActionsComponent,
  ],
  templateUrl: './report-management-list.component.html',
  styleUrl: '../../../shared/styles/report-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportManagementListComponent implements OnInit {
  readonly facade = inject(ReportManagementFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('groupColTemplate', { static: true }) groupColTemplate!: TemplateRef<unknown>;
  @ViewChild('formatColTemplate', { static: true }) formatColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly maxLength = REPORT_CONFIG_MAX_LENGTH;
  readonly permissionCode = REPORT_FUNCTION_CODE.MANAGEMENT;
  readonly activeStatus = REPORT_STATUS.ACTIVE;
  private readonly langTick = signal(0);
  readonly statusOptions = computed(() => {
    this.langTick();
    return buildStatusOptions((key) => this.translate.instant(key));
  });

  /** Thao tác phụ gom vào menu ⋮ — Rule §11.1. */
  readonly rowMenuItems: RowActionMenuItem[] = [
    {
      labelKey: 'reportConfig.action.parameters',
      icon: 'pi pi-sliders-h',
      action: MENU_ACTION.PARAMETERS,
    },
    { labelKey: 'common.copy', icon: 'pi pi-copy', action: MENU_ACTION.CLONE },
  ];

  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
    reportGroupId: [null as number | null],
    reportConnectionId: [null as number | null],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.translate.onLangChange
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => this.langTick.update((n) => n + 1));
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  ngOnInit(): void {
    this.columns = REPORT_MANAGEMENT_LIST_COLUMNS(
      this.groupColTemplate,
      this.formatColTemplate,
      this.statusColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  handleSearch(): void {
    const criteria = this.filterForm.getRawValue();
    const trimmedCriteria = {
      ...criteria,
      code: criteria.code?.trimStart() ?? criteria.code,
      name: criteria.name?.trimStart() ?? criteria.name,
    };
    this.filterForm.patchValue(trimmedCriteria);
    this.facade.search(trimmedCriteria);
  }

  handleSearchInput(event: Event, field: 'code' | 'name'): void {
    handleReportSearchInput(event, (value) => this.filterForm.controls[field].setValue(value));
  }

  handleReset(): void {
    this.filterForm.reset({
      code: '',
      name: '',
      reportGroupId: null,
      reportConnectionId: null,
      status: null,
    });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openDesigner('add');
  }

  handleEdit(row: ReportConfig): void {
    this.facade.openDesigner('edit', row);
  }

  handleDelete(row: ReportConfig): void {
    this.facade.confirmDelete(row);
  }

  handleMenuAction(action: string, row: ReportConfig): void {
    if (action === MENU_ACTION.PARAMETERS) {
      this.facade.openParameterConfig(row);
      return;
    }
    if (action === MENU_ACTION.CLONE) {
      this.facade.openDesigner('copy', row);
    }
  }

  /** Nhãn nhóm báo cáo cho cột bảng (backend trả id, dropdown đã có nhãn). */
  groupLabel(groupId?: number | null): string {
    return this.facade.groupOptions().find((option) => option.value === groupId)?.label ?? '';
  }

  /** Liệt kê các định dạng xuất đang bật của một báo cáo. */
  formatLabel(row: ReportConfig): string {
    const enabled: string[] = [];
    if (row.exportPdf === 1) {
      enabled.push('PDF');
    }
    if (row.exportExcel === 1) {
      enabled.push('XLSX');
    }
    if (row.exportXls === 1) {
      enabled.push('XLS');
    }
    if (row.exportDoc === 1) {
      enabled.push('DOCX');
    }
    if (row.exportCsv === 1) {
      enabled.push('CSV');
    }
    return enabled.join(', ');
  }
}
