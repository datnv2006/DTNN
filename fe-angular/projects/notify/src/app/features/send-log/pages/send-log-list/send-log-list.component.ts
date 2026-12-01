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
  SEND_LOG_CHANNEL_META,
  SEND_LOG_PAGE_SIZE_OPTIONS,
  SEND_LOG_STATUS_META,
  SEND_LOG_STATUS_OPTIONS,
} from '../../constants/send-log.const';
import type { NotifySendLog } from '../../dto/send-log.dto';
import { SendLogFacade } from '../../send-log.facade';
import { SEND_LOG_LIST_COLUMNS } from './send-log-list.const';

const MENU_ACTION_TRACE = 'trace';

/**
 * Nút "Xem trọn sự kiện" hiện THẲNG cạnh nút Xem (kéo khỏi ⋮ bằng `inlineKeys`). Hai mảng hằng
 * cấp module — bản `disabled` cho dòng không có `correlationId` — để tham chiếu không đổi giữa
 * các vòng CD (`RowActionsComponent` cache menu theo tham chiếu).
 */
const TRACE_ITEMS: RowActionMenuItem[] = [
  { action: MENU_ACTION_TRACE, labelKey: 'sendLog.action.trace', icon: 'pi pi-sitemap' },
];
const TRACE_ITEMS_DISABLED: RowActionMenuItem[] = [{ ...TRACE_ITEMS[0], disabled: true }];
const TRACE_INLINE_KEYS: string[] = [MENU_ACTION_TRACE];

/**
 * Màn tra cứu log gửi thông báo — khuôn màn TRA LOG: lọc + phân trang + dialog chi tiết,
 * KHÔNG có thêm/sửa/xoá (log là bản ghi, không sửa được).
 *
 * Toàn bộ UI dựng từ `@cdtnn-core/ui` — đổi giao diện UI/UX về sau chỉ sửa ở lib.
 *
 * Component MỎNG: chỉ inject facade, giữ 2 FormGroup và forward event (Rule §3).
 */
@Component({
  selector: 'ntf-send-log-list',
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
  templateUrl: './send-log-list.component.html',
  styleUrl: './send-log-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class SendLogListComponent implements OnInit {
  readonly facade = inject(SendLogFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('channelTemplate', { static: true }) channelTemplate!: TemplateRef<unknown>;
  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = SEND_LOG_PAGE_SIZE_OPTIONS;
  readonly traceItems = TRACE_ITEMS;
  readonly traceItemsDisabled = TRACE_ITEMS_DISABLED;
  readonly traceInlineKeys = TRACE_INLINE_KEYS;
  /** Mở SẴN lọc nâng cao: khoảng thời gian là điều kiện quan trọng nhất của màn này. */
  readonly advancedFilterVisible = signal(true);
  columns: ColumnDefinition[][] = [];

  /** Tìm nhanh: backend tìm CHỨA, không phân biệt hoa thường, trên tiêu đề + nội dung đã render. */
  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    recipient: [''],
    eventCode: [''],
    channelCode: [null as string | null],
    status: [null as string | null],
    errorOnly: [null as boolean | null],
    correlationId: [''],
    createdFrom: [''],
    createdTo: [''],
  });

  /**
   * Nhãn DỊCH SẴN bằng `instant()`: `cmm-select` nhận chuỗi thô cho `optionLabel`, KHÔNG chạy
   * pipe `translate`. Truyền khoá i18n vào đây thì dropdown hiện đúng chữ "sendLog.status.sent".
   */
  readonly statusOptions: { label: string; value: string }[] = SEND_LOG_STATUS_OPTIONS.map((o) => ({
    label: this.translate.instant(o.labelKey),
    value: o.value,
  }));

  readonly channelOptions: { label: string; value: string }[] = Object.entries(SEND_LOG_CHANNEL_META).map(
    ([value, meta]) => ({ label: this.translate.instant(meta.label), value }),
  );

  /**
   * CHỈ có option "Có". Lọc `false` mang nghĩa "chỉ lấy lượt KHÔNG lỗi", khác hẳn ý "không lọc
   * theo lỗi" — bỏ chọn (`showClear`) mới là không lọc.
   */
  readonly errorOnlyOptions: { label: string; value: boolean }[] = [
    { label: this.translate.instant('common.yes'), value: true },
  ];

  ngOnInit(): void {
    this.columns = SEND_LOG_LIST_COLUMNS(
      this.channelTemplate,
      this.statusTemplate,
      this.dateTemplate,
      this.actionColTemplate,
    );
    // Điền sẵn khoảng thời gian mặc định vào form để người dùng THẤY mình đang lọc theo gì —
    // facade cũng dùng đúng khoảng đó cho lần nạp đầu.
    const range = this.facade.defaultRangeDates();
    this.filterForm.patchValue({
      createdFrom: toLocalInput(range.from, false),
      createdTo: toLocalInput(range.to, true),
    });
    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  /** Tìm nhanh và nút "Tìm kiếm" của khối lọc nâng cao dùng CHUNG — luôn gộp cả 2 form. */
  handleSearch(): void {
    const v = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickForm.getRawValue().keyword || undefined,
      recipient: v.recipient || undefined,
      eventCode: v.eventCode || undefined,
      channelCode: v.channelCode ?? undefined,
      status: v.status ?? undefined,
      errorOnly: v.errorOnly === true ? true : undefined,
      correlationId: v.correlationId || undefined,
      createdFrom: v.createdFrom ? new Date(v.createdFrom).toISOString() : undefined,
      createdTo: v.createdTo ? new Date(v.createdTo).toISOString() : undefined,
    });
  }

  handleReset(): void {
    this.quickForm.reset();
    this.filterForm.reset();
    const range = this.facade.defaultRangeDates();
    this.filterForm.patchValue({
      createdFrom: toLocalInput(range.from, false),
      createdTo: toLocalInput(range.to, true),
    });
    this.facade.reset();
  }

  handlePageChange(state: CDTNNPaginatorState): void {
    this.facade.changePage(state);
  }

  handleSortChange(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handleView(row: NotifySendLog): void {
    this.facade.openDetail(row);
  }

  handleMenuAction(action: string, row: NotifySendLog): void {
    if (action === MENU_ACTION_TRACE) {
      this.handleTrace(row);
    }
  }

  /** Xem trọn một sự kiện: mọi người nhận, mọi kênh của cùng `correlationId`. */
  handleTrace(row: NotifySendLog): void {
    if (!row.correlationId) {
      return;
    }
    this.filterForm.patchValue({ correlationId: row.correlationId, createdFrom: '', createdTo: '' });
    this.facade.traceByCorrelationId(row.correlationId);
  }

  toggleAdvanced(): void {
    this.advancedFilterVisible.update((v) => !v);
  }

  /**
   * `formatDate(value, withTime)` — tham số 2 là CÓ/KHÔNG kèm giờ, không phải chuỗi format.
   * KHÔNG dùng `DatePipe` của Angular (Rule §11.7).
   */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }

  statusMeta(status?: string | null): { label: string; status: StatusType } {
    // Trạng thái lạ (backend thêm mã mới mà FE chưa cập nhật) hiện mã THÔ + màu xám, không rơi
    // xuống ô trống — thấy mã lạ thì biết phải bổ sung, còn ô trống thì không nói gì.
    return SEND_LOG_STATUS_META[status ?? ''] ?? { label: status ?? '—', status: 'disabled' };
  }

  channelMeta(channel?: string | null): { label: string; status: StatusType } {
    return SEND_LOG_CHANNEL_META[channel ?? ''] ?? { label: channel ?? '—', status: 'disabled' };
  }

  /** Khoá i18n thì dịch, mã thô thì trả nguyên — dùng cho nhãn badge có thể là 1 trong 2. */
  badgeText(meta: { label: string }): string {
    return meta.label.includes('.') ? this.translate.instant(meta.label) : meta.label;
  }
}

/**
 * `Date` -> giá trị cho `<input type="datetime-local">` (`yyyy-MM-ddTHH:mm:ss`, giờ ĐỊA PHƯƠNG).
 *
 * KHÔNG dùng `toISOString()` ở đây: nó đổi sang UTC, giờ VN lệch 7 tiếng nên ô ngày sẽ hiện sai
 * so với thứ đang thực sự được lọc. Việc đổi sang UTC diễn ra lúc GỬI (xem `send-log.facade.ts`),
 * không phải lúc hiển thị.
 */
function toLocalInput(d: Date, endOfDay: boolean): string {
  const p = (n: number): string => String(n).padStart(2, '0');
  const date = `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
  return `${date}T${endOfDay ? '23:59:59' : '00:00:00'}`;
}
