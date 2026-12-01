import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  inject,
  OnInit,
  signal,
  TemplateRef,
  ViewChild,
} from '@angular/core';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { formatDate } from '@utils/format-date';
import { AuditLogFacade } from '../../audit-log.facade';
import { AUDIT_LOG_PAGE_SIZE_OPTIONS, auditActionMeta } from '../../constants/audit-log.const';
import type { AuditLog } from '../../dto/audit-log.dto';
import { AUDIT_LOG_LIST_COLUMNS } from './audit-log-list.const';

/**
 * Màn tra lịch sử thay đổi dữ liệu (S11) — **read-only**, không có Thêm/Sửa/Xoá.
 *
 * Toàn bộ UI dựng từ component của `@cdtnn-core/ui` (`cdtnn-table`, `cdtnn-paginator`,
 * `CmmInputText`, `cmm-select`, `CmmButtonComponent`, `StatusBadgeDirective`) — đổi giao diện
 * UI/UX về sau chỉ sửa ở lib, không phải sửa màn này.
 *
 * Component MỎNG: chỉ inject facade, giữ 2 FormGroup và forward event (Rule §3).
 */
@Component({
  selector: 'log-audit-log-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './audit-log-list.component.html',
  styleUrl: './audit-log-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class AuditLogListComponent implements OnInit {
  readonly facade = inject(AuditLogFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('appTemplate', { static: true }) appTemplate!: TemplateRef<unknown>;
  @ViewChild('actionTemplate', { static: true }) actionTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  /** Ô ngày nằm trong `@if` lọc nâng cao ⇒ không `static`, ẩn lọc thì `undefined`. */
  @ViewChild('fromDateInput') fromDateInput?: ElementRef<HTMLInputElement>;
  @ViewChild('toDateInput') toDateInput?: ElementRef<HTMLInputElement>;

  readonly pageSizeOptions = AUDIT_LOG_PAGE_SIZE_OPTIONS;
  /** Mở SẴN lọc nâng cao: khoảng ngày là điều kiện quan trọng nhất của màn này. */
  readonly advancedFilterVisible = signal(true);
  columns: ColumnDefinition[][] = [];

  /** Lỗi inline dưới ô ngày (khoá i18n) — có lỗi thì KHÔNG gọi tìm kiếm. */
  readonly fromDateError = signal<string | null>(null);
  readonly toDateError = signal<string | null>(null);

  /** Tìm nhanh: tên bảng — backend tìm CHỨA, không phân biệt hoa thường. */
  readonly quickForm = this.fb.group({ tableName: [''] });

  /**
   * Lọc nâng cao. `fromDate`/`toDate` (dạng `yyyy-MM-dd` của `<input type="date">`) điền sẵn 7 ngày
   * gần nhất (log rất lớn). Tên bảng KHÔNG lặp ở đây — đã có ô tìm nhanh trên header.
   */
  readonly filterForm = this.fb.group({
    appCode: [null as string | null],
    action: [null as string | null],
    userId: [''],
    rowId: [''],
    fromDate: [''],
    toDate: [''],
  });

  /** Loại thao tác — 3 giá trị cố định của `EntityAuditListener`, không phải danh mục DB. */
  /**
   * Nhan DICH SAN bang `instant()`: `cmm-select` nhan chuoi tho cho `optionLabel`, KHONG chay
   * pipe `translate`. Truyen khoa i18n vao day thi dropdown hien dung chu "auditLog.action.insert".
   */
  readonly actionOptions: { label: string; value: string }[] = [
    { label: this.translate.instant('auditLog.action.insert'), value: 'INSERT' },
    { label: this.translate.instant('auditLog.action.update'), value: 'UPDATE' },
    { label: this.translate.instant('auditLog.action.delete'), value: 'DELETE' },
  ];

  ngOnInit(): void {
    this.columns = AUDIT_LOG_LIST_COLUMNS(this.appTemplate, this.actionTemplate, this.dateTemplate, this.actionColTemplate);

    const range = this.facade.defaultRange();
    this.filterForm.patchValue(range);

    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  /**
   * Tìm nhanh và nút "Tìm kiếm" của khối lọc nâng cao dùng CHUNG — luôn gộp cả 2 form, nên tìm
   * nhanh vẫn giữ khoảng ngày đang chọn (bỏ đi là quét cả collection).
   */
  handleSearch(): void {
    if (!this.validateDates()) {
      return;
    }
    const v = this.filterForm.getRawValue();
    this.facade.search({
      tableName: this.quickForm.getRawValue().tableName || undefined,
      appCode: v.appCode || undefined,
      action: v.action || undefined,
      userId: v.userId || undefined,
      rowId: v.rowId || undefined,
      fromDate: v.fromDate || undefined,
      toDate: v.toDate || undefined,
    });
  }

  handleReset(): void {
    this.clearDateErrors();
    this.quickForm.reset();
    this.filterForm.reset();
    this.filterForm.patchValue(this.facade.defaultRange());
    this.facade.reset();
  }

  handlePageChange(state: CDTNNPaginatorState): void {
    this.facade.changePage(state);
  }

  handleSortChange(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handleView(row: AuditLog): void {
    this.facade.openDetail(row);
  }

  toggleAdvanced(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  /**
   * Hien thi `DD/MM/YYYY HH:mm:ss` (Rule §11.7) — KHONG dung DatePipe cua Angular.
   * `formatDate(value, withTime)`: tham so 2 la CO/KHONG kem gio, khong phai chuoi format.
   */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  actionMeta(action: string): { label: string; status: StatusType } {
    return auditActionMeta(action);
  }

  clearDateErrors(): void {
    this.fromDateError.set(null);
    this.toDateError.set(null);
  }

  /**
   * `<input type="date">` gõ ngày không có thật (30/02/2003) vẫn HIỆN chữ đã gõ nhưng `value` = `''`
   * ⇒ FormControl nhận rỗng, tìm kiếm bỏ qua ngày mà không báo gì. Chỉ `validity.badInput` của chính
   * phần tử DOM mới biết — nên đọc qua `ElementRef`, không dựa vào giá trị form.
   */
  private validateDates(): boolean {
    this.clearDateErrors();
    const invalid = 'auditLog.validation.invalidDate';
    if (this.fromDateInput?.nativeElement.validity.badInput) {
      this.fromDateError.set(invalid);
    }
    if (this.toDateInput?.nativeElement.validity.badInput) {
      this.toDateError.set(invalid);
    }
    if (this.fromDateError() || this.toDateError()) {
      return false;
    }
    // Cùng dạng `yyyy-MM-dd` ⇒ so chuỗi là so ngày.
    const { fromDate, toDate } = this.filterForm.getRawValue();
    if (fromDate && toDate && fromDate > toDate) {
      this.fromDateError.set('auditLog.validation.dateRange');
      return false;
    }
    return true;
  }
}
