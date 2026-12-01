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
import { HasPermissionDirective } from '@core/directives/has-permission.directive';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import {
  buildStatusOptions,
  handleReportSearchInput,
  REPORT_FUNCTION_CODE,
  REPORT_PAGE_SIZE_OPTIONS,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { ConnectionFacade } from '../../connection.facade';
import { CONNECTION_MAX_LENGTH, normalizeConnectionDriver } from '../../constants/connection.const';
import { ReportConnection } from '../../dto/connection.dto';
import { CONNECTION_LIST_COLUMNS } from './connection-list.const';

@Component({
  selector: 'cdtnn-connection-list',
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
  templateUrl: './connection-list.component.html',
  styleUrl: '../../../shared/styles/report-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ConnectionListComponent implements OnInit {
  readonly facade = inject(ConnectionFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('driverColTemplate', { static: true }) driverColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly maxLength = CONNECTION_MAX_LENGTH;
  readonly permissionCode = REPORT_FUNCTION_CODE.CONNECTION;
  readonly activeStatus = REPORT_STATUS.ACTIVE;

  private readonly langTick = signal(0);
  readonly statusOptions = computed(() => {
    this.langTick();
    return buildStatusOptions((key) => this.translate.instant(key));
  });

  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
    url: [''],
    username: [''],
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
    this.columns = CONNECTION_LIST_COLUMNS(
      this.driverColTemplate,
      this.statusColTemplate,
      this.dateColTemplate,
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
      url: criteria.url?.trimStart() ?? criteria.url,
      username: criteria.username?.trimStart() ?? criteria.username,
    };
    this.filterForm.patchValue(trimmedCriteria);
    this.facade.search(trimmedCriteria);
  }

  handleSearchInput(event: Event, field: 'code' | 'name' | 'url' | 'username'): void {
    handleReportSearchInput(event, (value) => this.filterForm.controls[field].setValue(value));
  }

  handleReset(): void {
    this.filterForm.reset({ code: '', name: '', url: '', username: '', status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleEdit(row: ReportConnection): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: ReportConnection): void {
    this.facade.confirmDelete(row);
  }

  /** Cột ngày: chuỗi ISO của backend -> `dd/MM/yyyy HH:mm:ss` (Rule §11.2). */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  displayDriver(value?: string | null): string {
    return normalizeConnectionDriver(value);
  }
}
