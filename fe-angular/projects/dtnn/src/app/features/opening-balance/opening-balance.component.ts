import {
  ChangeDetectionStrategy,
  Component,
  computed,
  type ElementRef,
  inject,
  type OnInit,
  signal,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormsModule } from '@angular/forms';
import {
  CDTNNTableModule,
  type ColumnDefinition,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmTagComponent,
  CmmTextDirective,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  ToastService,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate, fromApiDate, toApiDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { saveAs } from 'file-saver';
import { finalize, forkJoin } from 'rxjs';
import { OpeningBalanceLineDialogComponent } from './components/opening-balance-line-dialog/opening-balance-line-dialog.component';
import type {
  OpeningBalanceLine,
  OpeningBalanceOptions,
  OpeningBalanceRow,
  OpeningBalanceState,
} from './opening-balance.dto';
import { OpeningBalanceService } from './opening-balance.service';
import { OPENING_BALANCE_COLUMNS } from './opening-balance.const';
import { errorLines, toLine, toRows } from './opening-balance.util';

const EMPTY_OPTIONS: OpeningBalanceOptions = { locations: [], goods: [] };

/**
 * Màn **Hệ thống › Số dư khởi tạo** (md luu-kho/so-du-khoi-tao.md): nhập tay từng dòng / Nhập từ Excel, Lưu (ghi cả
 * màn vào tồn kho), Chốt số (một chiều — sau chốt bảng chỉ đọc, trạng thái Đã chốt). Mốc khởi tạo chung toàn hệ thống.
 */
@Component({
  selector: 'dtnn-opening-balance',
  standalone: true,
  imports: [
    FormsModule,
    TranslatePipe,
    CDTNNTableModule,
    CmmButtonComponent,
    CmmDatepickerComponent,
    CmmHeadingDirective,
    CmmTagComponent,
    CmmTextDirective,
    RowActionsComponent,
  ],
  templateUrl: './opening-balance.component.html',
  styleUrl: './opening-balance.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class OpeningBalanceComponent implements OnInit {
  private readonly service = inject(OpeningBalanceService);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);

  @ViewChild('numberColTemplate', { static: true }) numberColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  @ViewChild('fileInput') fileInput?: ElementRef<HTMLInputElement>;

  readonly columns = signal<ColumnDefinition[][]>([]);
  readonly options = signal<OpeningBalanceOptions>(EMPTY_OPTIONS);
  readonly rows = signal<OpeningBalanceRow[]>([]);
  readonly locked = signal(false);
  readonly lockedInfo = signal('');
  readonly loading = signal(false);
  readonly busy = signal(false);
  readonly dirty = signal(false);
  readonly errors = signal<string[]>([]);
  openingDate: Date | null = null;
  private nextKey = 1;

  readonly canLock = computed(() => !(this.locked() || this.dirty()) && this.rows().length > 0 && !this.busy());

  ngOnInit(): void {
    this.columns.set(OPENING_BALANCE_COLUMNS(this.numberColTemplate, this.actionColTemplate));
    this.loading.set(true);
    forkJoin([this.service.options(), this.service.get()])
      .pipe(finalize(() => this.loading.set(false)))
      .subscribe(([options, state]) => {
        this.options.set(options);
        this.apply(state);
      });
  }

  addLine(): void {
    this.openLineDialog();
  }

  editLine(row: OpeningBalanceRow): void {
    this.openLineDialog(row);
  }

  removeLine(row: OpeningBalanceRow): void {
    this.rows.update((rows) => rows.filter((r) => r.key !== row.key));
    this.markDirty();
  }

  onDateChange(): void {
    this.markDirty();
  }

  downloadTemplate(): void {
    this.service.template().subscribe((blob) => saveAs(blob, 'mau-so-du-khoi-tao.xlsx'));
  }

  chooseFile(): void {
    this.fileInput?.nativeElement.click();
  }

  /** Đọc file → thay toàn bộ dòng trên lưới (như prototype); bấm Lưu mới ghi. */
  importFile(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.busy.set(true);
    this.errors.set([]);
    this.service
      .importFile(file)
      .pipe(finalize(() => this.busy.set(false)))
      .subscribe({
        next: (lines) => {
          // Dòng đã phát sinh xuất kho không sửa/xoá được ⇒ giữ lại, file thay các dòng còn lại
          const kept = this.rows()
            .filter((r) => r.consumed === true)
            .map((r) => ({ ...toLine(r), consumed: true }));
          this.setRows([...kept, ...lines]);
          this.markDirty();
          this.toast.success(this.translate.instant('openingBalance.message.importSuccess', { count: lines.length }));
        },
        error: (error: unknown) => this.showErrors(error),
      });
  }

  save(): void {
    if (!this.openingDate) {
      this.errors.set([this.translate.instant('openingBalance.message.openingDateRequired')]);
      return;
    }
    this.busy.set(true);
    this.errors.set([]);
    this.service
      .save({ openingDate: toApiDate(this.openingDate), lines: this.rows().map(toLine) })
      .pipe(finalize(() => this.busy.set(false)))
      .subscribe({
        next: (state) => {
          this.apply(state);
          this.toast.success(this.translate.instant('openingBalance.message.saveSuccess'));
        },
        error: (error: unknown) => this.showErrors(error),
      });
  }

  /** Chốt một chiều — hỏi lại trước khi chốt. */
  lock(): void {
    this.feedback.confirm({
      titleKey: 'openingBalance.action.lock',
      descriptionKey: 'openingBalance.message.lockConfirm',
      iconType: DIALOG_ICON_ENUM.WARNING,
      onConfirm: () => {
        this.busy.set(true);
        this.service
          .lock()
          .pipe(finalize(() => this.busy.set(false)))
          .subscribe({
            next: (state) => {
              this.apply(state);
              this.toast.success(this.translate.instant('openingBalance.message.lockSuccess'));
            },
            error: (error: unknown) => this.showErrors(error),
          });
      },
    });
  }

  displayNumber(value: number | null): string {
    return value == null ? '' : formatNumber(value, 3);
  }

  canModify(row: OpeningBalanceRow): boolean {
    return !this.locked() && row.consumed !== true;
  }

  private openLineDialog(row?: OpeningBalanceRow): void {
    this.dialogService
      .openDialog(
        OpeningBalanceLineDialogComponent,
        { options: this.options(), line: row ? toLine(row) : undefined },
        { width: '760px', dismissableMask: false },
      )
      .subscribe((result: unknown) => {
        const line = result as OpeningBalanceLine | null | undefined;
        if (!line) {
          return;
        }
        const [next] = toRows([line], this.options(), row?.key ?? this.nextKey++);
        this.rows.update((rows) => (row ? rows.map((r) => (r.key === row.key ? next : r)) : [...rows, next]));
        this.markDirty();
      });
  }

  private apply(state: OpeningBalanceState): void {
    this.locked.set(state.locked);
    this.columns.set(OPENING_BALANCE_COLUMNS(this.numberColTemplate, this.actionColTemplate, !state.locked));
    this.lockedInfo.set(state.locked ? `${state.lockedBy ?? ''} · ${formatDate(state.lockedAt, true)}` : '');
    this.openingDate = fromApiDate(state.openingDate);
    this.setRows(state.lines ?? []);
    this.dirty.set(false);
    this.errors.set([]);
  }

  private setRows(lines: OpeningBalanceLine[]): void {
    const rows = toRows(lines, this.options(), this.nextKey);
    this.nextKey += rows.length;
    this.rows.set(rows);
  }

  private markDirty(): void {
    this.dirty.set(true);
  }

  private showErrors(error: unknown): void {
    const lines = errorLines(error);
    this.errors.set(lines.length ? lines : [this.translate.instant('openingBalance.message.failed')]);
    this.toast.error(this.translate.instant('openingBalance.message.hasErrors', { count: this.errors().length }));
  }
}
