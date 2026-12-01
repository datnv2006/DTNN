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
  StatusType,
} from '@cdtnn-core/ui';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { TooltipModule } from 'primeng/tooltip';
import { REPORT_PAGE_SIZE_OPTIONS } from '../../../shared/constants/report-shared.const';
import { SelectOption } from '../../../shared/dto/report-shared.dto';
import {
  EXPORT_HISTORY_MAX_LENGTH,
  EXPORT_JOB_STATUS_META,
  EXPORT_JOB_STATUS_OPTION_KEYS,
} from '../../constants/export-history.const';
import { ReportExportHistory } from '../../dto/export-history.dto';
import { ExportHistoryFacade } from '../../export-history.facade';
import { EXPORT_HISTORY_LIST_COLUMNS } from './export-history-list.const';

/** 1 KB = 1024 B — hiển thị kích thước file cho dễ đọc. */
const BYTES_PER_KB = 1024;

@Component({
  selector: 'cdtnn-export-history-list',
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
    TooltipModule,
  ],
  templateUrl: './export-history-list.component.html',
  styleUrl: '../../../shared/styles/report-list.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ExportHistoryListComponent implements OnInit {
  readonly facade = inject(ExportHistoryFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('sizeColTemplate', { static: true }) sizeColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = REPORT_PAGE_SIZE_OPTIONS;
  readonly maxLength = EXPORT_HISTORY_MAX_LENGTH;

  private readonly langTick = signal(0);
  readonly statusOptions = computed<SelectOption[]>(() => {
    this.langTick();
    return EXPORT_JOB_STATUS_OPTION_KEYS.map((item) => ({
      label: this.translate.instant(item.labelKey),
      value: item.value,
    }));
  });

  readonly filterForm = this.fb.group({
    reportCode: [''],
    reportName: [''],
    note: [''],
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
    this.columns = EXPORT_HISTORY_LIST_COLUMNS(
      this.statusColTemplate,
      this.sizeColTemplate,
      this.dateColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  handleSearch(): void {
    this.facade.search(this.filterForm.getRawValue());
  }

  handleReset(): void {
    this.filterForm.reset({ reportCode: '', reportName: '', note: '', status: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleRefresh(): void {
    this.facade.refresh();
  }

  handleDownload(row: ReportExportHistory): void {
    this.facade.download(row);
  }

  statusBadge(status?: number | null): StatusType {
    return EXPORT_JOB_STATUS_META[status ?? -1]?.badge ?? 'disabled';
  }

  statusLabel(status?: number | null): string {
    const key = EXPORT_JOB_STATUS_META[status ?? -1]?.labelKey;
    return key ? this.translate.instant(key) : '';
  }

  /** Kích thước file: hiển thị KB, tối đa 2 chữ số thập phân (Rule §11.3). */
  displaySize(bytes?: number | null): string {
    if (bytes === null || bytes === undefined) {
      return '';
    }
    return `${formatNumber(bytes / BYTES_PER_KB)} KB`;
  }

  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
