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
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ConnectionService } from '../../../connection/services/connection.service';
import {
  buildStatusOptions,
  handleReportSearchInput,
  REPORT_FUNCTION_CODE,
  REPORT_PAGE_SIZE_OPTIONS,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { SelectOption } from '../../../shared/dto/report-shared.dto';
import { ApiConfigFacade } from '../../api-config.facade';
import {
  API_CONFIG_MAX_LENGTH,
  API_SOURCE_TYPE_OPTION_KEYS,
} from '../../constants/api-config.const';
import { ReportApi } from '../../dto/api-config.dto';
import { API_CONFIG_LIST_COLUMNS } from './api-config-list.const';

@Component({
  selector: 'cdtnn-api-config-list',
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
  templateUrl: './api-config-list.component.html',
  styleUrl: '../../../shared/styles/report-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApiConfigListComponent implements OnInit {
  readonly facade = inject(ApiConfigFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly connectionService = inject(ConnectionService);

  @ViewChild('typeColTemplate', { static: true }) typeColTemplate!: TemplateRef<unknown>;
  @ViewChild('paramColTemplate', { static: true }) paramColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly maxLength = API_CONFIG_MAX_LENGTH;
  readonly permissionCode = REPORT_FUNCTION_CODE.API_CONFIG;
  readonly activeStatus = REPORT_STATUS.ACTIVE;
  private readonly langTick = signal(0);
  readonly statusOptions = computed(() => {
    this.langTick();
    return buildStatusOptions((key) => this.translate.instant(key));
  });

  readonly typeOptions = computed<SelectOption[]>(() => {
    this.langTick();
    return API_SOURCE_TYPE_OPTION_KEYS.map((item) => ({
      label: this.translate.instant(item.labelKey),
      value: item.value,
    }));
  });

  readonly connectionOptions = signal<SelectOption[]>([]);

  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
    type: [null as number | null],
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
    this.columns = API_CONFIG_LIST_COLUMNS(
      this.typeColTemplate,
      this.paramColTemplate,
      this.statusColTemplate,
      this.actionColTemplate,
    );
    this.loadConnectionOptions();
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
    this.filterForm.reset({ code: '', name: '', type: null, reportConnectionId: null, status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleEdit(row: ReportApi): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: ReportApi): void {
    this.facade.confirmDelete(row);
  }

  /** Nhãn loại nguồn API cho cột bảng. */
  typeLabel(type?: number | null): string {
    return this.typeOptions().find((option) => option.value === type)?.label ?? '';
  }

  /** Danh sách mã tham số hiển thị gọn trên 1 dòng. */
  paramLabel(codes?: string[] | null): string {
    return (codes ?? []).join(', ');
  }

  private loadConnectionOptions(): void {
    this.connectionService.getOptions().subscribe({
      next: (rows) =>
        this.connectionOptions.set(rows.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id }))),
    });
  }
}
