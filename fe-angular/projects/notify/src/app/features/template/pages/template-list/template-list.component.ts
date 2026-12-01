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
import { TranslateModule, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { type RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import {
  TEMPLATE_MAX_LENGTH,
  TEMPLATE_PAGE_SIZE_OPTIONS,
  TEMPLATE_STATUS,
  TEMPLATE_STATUS_META,
} from '../../constants/template.const';
import type { NtfTemplate } from '../../dto/template.dto';
import { TemplateFacade } from '../../template.facade';
import { TEMPLATE_LIST_COLUMNS } from './template-list.const';

/** Hành động trong menu ⋮ — Copy không có chỗ trong 3 nút trực tiếp của `cdtnn-row-actions`. */
const MENU_ACTION_COPY = 'copy';

/**
 * Dòng **hết hiệu lực**: Sửa/Xóa bị ẩn nên "Sao chép" được kéo khỏi ⋮ ra hiện thẳng (cùng luật
 * màn `ap-domain` của dtnn). Hằng cấp module để tham chiếu không đổi giữa các vòng CD.
 */
const INACTIVE_INLINE_KEYS: string[] = [MENU_ACTION_COPY];
const NO_INLINE_KEYS: string[] = [];

/**
 * Màn cấu hình template thông báo — khuôn màn DANH MỤC (hanx chốt 2026-09-08):
 * list + tìm kiếm + Thêm · Sửa · Xoá · Copy, thêm/sửa/copy mở dialog.
 *
 * Toàn bộ UI dựng từ `@cdtnn-core/ui` — đổi giao diện UI/UX về sau chỉ sửa ở lib.
 *
 * Component MỎNG: chỉ inject facade, giữ 2 FormGroup và forward event (Rule §3).
 */
@Component({
  selector: 'ntf-template-list',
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
  templateUrl: './template-list.component.html',
  styleUrl: './template-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class TemplateListComponent implements OnInit {
  readonly facade = inject(TemplateFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);

  @ViewChild('statusTemplate', { static: true }) statusTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTemplate', { static: true }) dateTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = TEMPLATE_PAGE_SIZE_OPTIONS;
  readonly maxLength = TEMPLATE_MAX_LENGTH;
  readonly inactiveInlineKeys = INACTIVE_INLINE_KEYS;
  readonly noInlineKeys = NO_INLINE_KEYS;
  readonly advancedFilterVisible = signal(false);
  columns: ColumnDefinition[][] = [];

  /** Tìm nhanh phủ `eventCode` + `titleTemplate` (backend `hasKeyword`). */
  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    orgUnitCode: [null as string | null],
    moduleCode: [null as string | null],
    channelCode: [null as string | null],
    eventCode: [''],
    status: [null as number | null],
  });

  /**
   * Nhan DICH SAN bang `instant()`: `cmm-select` nhan chuoi tho cho `optionLabel`, KHONG chay
   * pipe `translate`. Truyen khoa i18n vao day thi dropdown hien dung chu "common.active".
   * (Cung cach `ap-domain-list` cua dtnn dich nhan breadcrumb.)
   */
  readonly statusOptions: { label: string; value: number }[] = [
    { label: this.translate.instant('common.active'), value: TEMPLATE_STATUS.ACTIVE },
    { label: this.translate.instant('common.inactive'), value: TEMPLATE_STATUS.INACTIVE },
  ];

  /** Copy nằm trong menu ⋮ — `cdtnn-row-actions` chỉ có 3 nút trực tiếp Sửa/Xoá/Xem. */
  readonly rowMenuItems: RowActionMenuItem[] = [{ action: MENU_ACTION_COPY, labelKey: 'notifyTemplate.action.copy', icon: 'pi pi-copy' }];

  ngOnInit(): void {
    this.columns = TEMPLATE_LIST_COLUMNS(this.statusTemplate, this.dateTemplate, this.actionColTemplate);
    this.facade.init();
    this.destroyRef.onDestroy(() => this.facade.destroy());
  }

  /**
   * Tìm nhanh (Enter / kính lúp) và nút "Tìm kiếm" của khối lọc nâng cao dùng CHUNG hàm này —
   * luôn gộp cả 2 form. Trước đây tìm nhanh bỏ mất điều kiện lọc nâng cao đang nhập (khuôn
   * `ap-domain-list`: điều kiện đã nhập vẫn hiệu lực dù khối lọc đang ẩn).
   */
  handleSearch(): void {
    const v = this.filterForm.getRawValue();
    this.facade.search({
      keyword: this.quickForm.getRawValue().keyword || undefined,
      orgUnitCode: v.orgUnitCode ?? undefined,
      moduleCode: v.moduleCode ?? undefined,
      channelCode: v.channelCode ?? undefined,
      eventCode: v.eventCode || undefined,
      status: v.status ?? undefined,
    });
  }

  handleReset(): void {
    this.quickForm.reset();
    this.filterForm.reset();
    this.facade.reset();
  }

  handlePageChange(state: CDTNNPaginatorState): void {
    this.facade.changePage(state);
  }

  handleSortChange(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: NtfTemplate): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: NtfTemplate): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: NtfTemplate): void {
    this.facade.confirmDelete(row);
  }

  /** Xoá ở màn này là xoá MỀM (`STATUS=0`) — dòng đã hết hiệu lực thì Sửa/Xóa vô nghĩa. */
  isInactive(row: NtfTemplate): boolean {
    return row.status !== TEMPLATE_STATUS.ACTIVE;
  }

  handleMenuAction(action: string, row: NtfTemplate): void {
    if (action === MENU_ACTION_COPY) {
      this.facade.openFormDialog('copy', row);
    }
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

  statusMeta(status: number): { label: string; status: StatusType } {
    return TEMPLATE_STATUS_META[status] ?? { label: String(status), status: 'disabled' };
  }
}
