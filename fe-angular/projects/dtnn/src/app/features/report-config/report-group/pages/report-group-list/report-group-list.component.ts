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
import { formatDate } from '@utils/format-date';
import {
  buildStatusOptions,
  handleReportSearchInput,
  REPORT_FUNCTION_CODE,
  REPORT_PAGE_SIZE_OPTIONS,
  REPORT_STATUS,
} from '../../../shared/constants/report-shared.const';
import { REPORT_GROUP_MAX_LENGTH } from '../../constants/report-group.const';
import { ReportGroup } from '../../dto/report-group.dto';
import { ReportGroupFacade } from '../../report-group.facade';
import { REPORT_GROUP_LIST_COLUMNS } from './report-group-list.const';

@Component({
  selector: 'cdtnn-report-group-list',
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
  templateUrl: './report-group-list.component.html',
  styleUrl: '../../../shared/styles/report-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ReportGroupListComponent implements OnInit {
  readonly facade = inject(ReportGroupFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly maxLength = REPORT_GROUP_MAX_LENGTH;
  readonly permissionCode = REPORT_FUNCTION_CODE.GROUP;
  readonly activeStatus = REPORT_STATUS.ACTIVE;
  private readonly langTick = signal(0);
  readonly statusOptions = computed(() => {
    this.langTick();
    return buildStatusOptions((key) => this.translate.instant(key));
  });

  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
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
    this.columns = REPORT_GROUP_LIST_COLUMNS(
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
    };
    this.filterForm.patchValue(trimmedCriteria);
    this.facade.search(trimmedCriteria);
  }

  handleSearchInput(event: Event, field: 'code' | 'name'): void {
    handleReportSearchInput(event, (value) => this.filterForm.controls[field].setValue(value));
  }

  handleReset(): void {
    this.filterForm.reset({ code: '', name: '', status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleEdit(row: ReportGroup): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: ReportGroup): void {
    this.facade.confirmDelete(row);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
