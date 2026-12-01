import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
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
  CmmCalendarComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  ColumnDefinition,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import {
  HTTP_LOG_ORIGIN,
  HTTP_LOG_ORIGIN_META,
  HTTP_LOG_PAGE_SIZE_OPTIONS,
  HTTP_LOG_SLOW_OPTIONS,
} from '../../constants/http-log.const';
import type { HttpLog } from '../../dto/http-log.dto';
import { HttpLogFacade, toLocalDateTimeParam } from '../../http-log.facade';
import { HTTP_LOG_LIST_COLUMNS } from './http-log-list.const';

/** HTTP status >= 400 -> đỏ. 3xx và 2xx đều coi là bình thường. */
const HTTP_STATUS_ERROR_FROM = 400;

const MENU_ACTION_TRACE = 'trace';

/**
 * Nút "Xem trọn vết" hiện THẲNG cạnh nút Xem (kéo khỏi ⋮ bằng `inlineKeys`). Dòng không có
 * `requestId` thì KHÔNG hiện nút (quy tắc chung: thao tác không dùng được thì ẩn, không làm mờ).
 * Hai mảng hằng cấp module để tham chiếu không đổi giữa các vòng CD (`RowActionsComponent` cache
 * menu theo tham chiếu).
 */
const TRACE_ITEMS: RowActionMenuItem[] = [
  { action: MENU_ACTION_TRACE, labelKey: 'httpLog.action.trace', icon: 'pi pi-sitemap' },
];
const NO_ITEMS: RowActionMenuItem[] = [];
const TRACE_INLINE_KEYS: string[] = [MENU_ACTION_TRACE];

/**
 * Màn tra log lượt gọi HTTP — **read-only**, không có Thêm/Sửa/Xoá.
 *
 * Toàn bộ UI dựng từ component của `@cdtnn-core/ui` — đổi giao diện UI/UX về sau chỉ sửa ở lib.
 *
 * Component MỎNG: chỉ inject facade, giữ 2 FormGroup và forward event (Rule §3).
 */
@Component({
  selector: 'log-http-log-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslateModule,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    CmmButtonComponent,
    CmmCalendarComponent,
    CmmHeadingDirective,
    CmmInputText,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmTextDirective,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './http-log-list.component.html',
  styleUrl: './http-log-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class HttpLogListComponent implements OnInit {
  readonly facade = inject(HttpLogFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('originTemplate', { static: true }) originTemplate!: TemplateRef<unknown>;
  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('durationTemplate', { static: true }) durationTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = HTTP_LOG_PAGE_SIZE_OPTIONS;
  readonly slowOptions = HTTP_LOG_SLOW_OPTIONS;
  readonly traceItems = TRACE_ITEMS;
  readonly noItems = NO_ITEMS;
  readonly traceInlineKeys = TRACE_INLINE_KEYS;
  /** Mở SẴN lọc nâng cao: khoảng thời gian là điều kiện quan trọng nhất của màn này. */
  readonly advancedFilterVisible = signal(true);
  columns: ColumnDefinition[][] = [];

  /** Lỗi inline dưới ô Từ thời điểm (khoá i18n) — có lỗi thì KHÔNG gọi tìm kiếm. */
  readonly dateRangeError = signal<string | null>(null);

  /**
   * Ô Từ/Đến: `cmm-calendar` cố định `dd/mm/yy HH:mm:ss` 24 giờ (Rule §11.7). KHÔNG dùng
   * `<input type="datetime-local">` — nó hiện theo ngôn ngữ trình duyệt, máy để tiếng Anh là ra dạng
   * 12 giờ AM/PM, sửa giờ mà không sửa AM/PM là lọc lệch 12 tiếng.
   */
  readonly dateTimeProps = (inputId: string) => ({
    inputId,
    dateFormat: 'dd/mm/yy',
    showTime: true,
    showSeconds: true,
    hourFormat: '24' as const,
    showIcon: true,
    iconDisplay: 'input' as const,
    showButtonBar: false,
    firstDayOfWeek: 1,
    fluid: true,
    placeholder: 'dd/mm/yyyy hh:mm:ss',
  });
  readonly fromProps = this.dateTimeProps('http-log-startedAtFrom');
  readonly toProps = this.dateTimeProps('http-log-startedAtTo');

  /** Tìm nhanh: đường dẫn — backend khớp CHỨA nên gõ `plan` là ra `/api/plan/search`. */
  readonly quickForm = this.fb.group({ path: [''] });

  /** Lọc nâng cao. Khoảng thời gian điền sẵn 1 ngày gần nhất (collection 417k doc). */
  readonly filterForm = this.fb.group({
    origin: [null as string | null],
    appName: [''],
    host: [''],
    method: [null as string | null],
    status: [null as number | null],
    errorOnly: [null as boolean | null],
    minDurationMs: [null as number | null],
    requestId: [''],
    startedAtFrom: [null as Date | null],
    startedAtTo: [null as Date | null],
  });

  /** Nhãn DỊCH SẴN — `cmm-select` nhận chuỗi thô cho `optionLabel`, không chạy pipe. */
  readonly originOptions: { label: string; value: string }[] = [
    { label: this.translate.instant('httpLog.origin.server'), value: HTTP_LOG_ORIGIN.SERVER },
    { label: this.translate.instant('httpLog.origin.client'), value: HTTP_LOG_ORIGIN.CLIENT },
  ];

  /** Method HTTP — hằng của giao thức, không phải danh mục DB nên không cần dịch. */
  readonly methodOptions: { label: string; value: string }[] = [
    'GET',
    'POST',
    'PUT',
    'PATCH',
    'DELETE',
  ].map((m) => ({ label: m, value: m }));

  readonly errorOnlyOptions: { label: string; value: boolean }[] = [
    { label: this.translate.instant('httpLog.filter.errorOnlyYes'), value: true },
  ];

  ngOnInit(): void {
    this.columns = HTTP_LOG_LIST_COLUMNS(
      this.originTemplate,
      this.statusTemplate,
      this.durationTemplate,
      this.dateTemplate,
      this.actionColTemplate,
    );

    this.filterForm.patchValue(this.facade.defaultRange());

    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  /**
   * Tìm nhanh và nút "Tìm kiếm" của khối lọc nâng cao dùng CHUNG — luôn gộp cả 2 form, nên tìm
   * nhanh vẫn giữ khoảng thời gian đang chọn (bỏ đi là quét cả collection).
   */
  handleSearch(): void {
    // Thoát trọn vết (đã xoá Mã request) mà 2 ô thời gian còn trống ⇒ trả khoảng mặc định, không
    // thì lần tìm này quét cả collection (920k doc).
    const raw = this.filterForm.getRawValue();
    if (this.facade.isTracing() && !raw.requestId?.trim() && !raw.startedAtFrom && !raw.startedAtTo) {
      this.filterForm.patchValue(this.facade.defaultRange());
    }
    if (!this.validateDateRange()) {
      return;
    }
    const v = this.filterForm.getRawValue();
    this.facade.search({
      path: this.quickForm.getRawValue().path || undefined,
      origin: v.origin || undefined,
      appName: v.appName || undefined,
      host: v.host || undefined,
      method: v.method || undefined,
      status: v.status ?? undefined,
      errorOnly: v.errorOnly ?? undefined,
      minDurationMs: v.minDurationMs ?? undefined,
      requestId: v.requestId || undefined,
      startedAtFrom: v.startedAtFrom ? toLocalDateTimeParam(v.startedAtFrom) : undefined,
      startedAtTo: v.startedAtTo ? toLocalDateTimeParam(v.startedAtTo) : undefined,
    });
  }

  clearDateRangeError(): void {
    this.dateRangeError.set(null);
  }

  handleReset(): void {
    this.clearDateRangeError();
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

  handleView(row: HttpLog): void {
    this.facade.openDetail(row);
  }

  /**
   * Xem trọn vết một request nghiệp vụ (1 lượt inbound + N lượt outbound).
   *
   * Đổ `requestId` vào form để người dùng thấy màn hình đang lọc theo cái gì, và **xoá khoảng
   * thời gian** — facade cũng xoá, vì lượt outbound có thể rơi ra ngoài khoảng đang chọn.
   */
  handleMenuAction(action: string, row: HttpLog): void {
    if (action === MENU_ACTION_TRACE) {
      this.handleTrace(row);
    }
  }

  handleTrace(row: HttpLog): void {
    if (!row.requestId) {
      return;
    }
    this.clearDateRangeError();
    this.quickForm.reset();
    this.filterForm.reset();
    this.filterForm.patchValue({ requestId: row.requestId });
    this.advancedFilterVisible.set(true);
    this.facade.traceByRequestId(row.requestId);
  }

  /** Từ thời điểm phải <= Đến thời điểm (so tới giây — 2 ô đều không có phần mili giây). */
  private validateDateRange(): boolean {
    this.clearDateRangeError();
    const { startedAtFrom, startedAtTo } = this.filterForm.getRawValue();
    if (startedAtFrom && startedAtTo && startedAtFrom.getTime() > startedAtTo.getTime()) {
      this.dateRangeError.set('httpLog.validation.dateRange');
      return false;
    }
    return true;
  }

  toggleAdvanced(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  /**
   * Hiển thị `DD/MM/YYYY HH:mm:ss` (Rule §11.7) — KHÔNG dùng `DatePipe` của Angular.
   * `formatDate(value, withTime)`: tham số 2 là CÓ/KHÔNG kèm giờ, không phải chuỗi format.
   */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  originMeta(origin: string): { label: string; status: StatusType } {
    return HTTP_LOG_ORIGIN_META[origin] ?? { label: origin, status: 'disabled' };
  }

  /** status rỗng nghĩa là lượt gọi chưa có response (timeout / lỗi mạng) — hiện dấu gạch. */
  statusMeta(status: number | null): { label: string; status: StatusType } {
    if (status === null || status === undefined) {
      return { label: '—', status: 'disabled' };
    }
    return { label: String(status), status: status >= HTTP_STATUS_ERROR_FROM ? 'danger' : 'active' };
  }
}
