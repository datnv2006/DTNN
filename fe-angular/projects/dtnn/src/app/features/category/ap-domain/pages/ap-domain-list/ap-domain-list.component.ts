import { CommonModule } from '@angular/common';
import {
  afterNextRender,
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
} from '@cdtnn-core/ui';
import { RowActionsComponent, RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { focusFormControl } from '@utils/focus-form-field';
import { formatDate } from '@utils/format-date';
import { trimStringControls } from '@utils/trim-string-controls';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { ApDomainFacade } from '../../ap-domain.facade';
import { AP_DOMAIN_MAX_LENGTH, AP_DOMAIN_PAGE_SIZE_OPTIONS, AP_DOMAIN_STATUS } from '../../constants/ap-domain.const';
import { ApDomain } from '../../dto/ap-domain.dto';
import { AP_DOMAIN_LIST_COLUMNS } from './ap-domain-list.const';

/** Thao tác phụ của dòng — Rule §11.1: chỉ Sửa/Xóa/Xem hiện trực tiếp, còn lại vào menu ⋮. */
const ROW_MENU_ITEMS: RowActionMenuItem[] = [{ labelKey: 'common.copy', icon: 'pi pi-copy', action: 'copy' }];

/**
 * Dòng **hết hiệu lực**: Sửa/Xóa bị ẩn nên "Nhân bản" được kéo khỏi ⋮ ra hiện thẳng — còn để
 * trong menu thì thao tác duy nhất dùng được lại nằm sau một cú bấm, mà nút ⋮ lúc đó chỉ chứa
 * đúng một mục.
 *
 * Khai ở cấp module để **tham chiếu không đổi** giữa các lần change detection; dựng mảng ngay
 * trong template (`[inlineKeys]="['copy']"`) là mỗi vòng CD lại ra mảng mới, ép getter
 * `inlineItems`/`overflowItems` của `RowActionsComponent` chạy lại vô ích trên từng dòng.
 */
const INACTIVE_INLINE_KEYS: string[] = ['copy'];
const NO_INLINE_KEYS: string[] = [];

@Component({
  selector: 'cdtnn-ap-domain-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CmmHeadingDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './ap-domain-list.component.html',
  styleUrl: './ap-domain-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ApDomainListComponent implements OnInit {
  readonly facade = inject(ApDomainFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);

  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = AP_DOMAIN_PAGE_SIZE_OPTIONS;
  readonly maxLength = AP_DOMAIN_MAX_LENGTH;
  readonly activeStatus = AP_DOMAIN_STATUS.ACTIVE;
  readonly rowMenuItems = ROW_MENU_ITEMS;
  readonly inactiveInlineKeys = INACTIVE_INLINE_KEYS;
  readonly noInlineKeys = NO_INLINE_KEYS;

  /**
   * Breadcrumb `Danh mục` → `Danh mục dùng chung` (`danh-muc-dung-chung.md` §Điều hướng).
   *
   * Nhãn dịch sẵn bằng `instant()` vì `MenuItem` của PrimeNG nhận chuỗi thô, không chạy pipe.
   * Mục cha không có `routerLink`: nhóm "Danh mục" là nhóm menu, không phải một màn.
   *
   * ⚠️ Prototype còn nút tròn `<<` quay về menu phân hệ — app Angular sidebar luôn hiện nên
   * không cần, cố ý bỏ.
   */

  /** Rule §11.10: mở màn ở chế độ **tìm nhanh**; bấm "Lọc nâng cao" mới hiện khối điều kiện. */
  readonly advancedFilterVisible = signal(false);

  /** Ô tìm nhanh — backend quét gộp Mã OR Tên (Rule §11.6). */
  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    type: [''],
    code: [''],
    name: [''],
    status: [null as number | null],
  });

  columns: ColumnDefinition[][] = [];

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Quy định chung #40: mở màn là con trỏ vào ô nhập đầu tiên — ô tìm nhanh.
    afterNextRender(() => focusFormControl(this.host.nativeElement, 'keyword'));
  }

  ngOnInit(): void {
    this.columns = AP_DOMAIN_LIST_COLUMNS(
      this.statusColTemplate,
      this.dateColTemplate,
      this.actionColTemplate,
    );
    this.facade.init();
  }

  /**
   * Bấm "Lọc nâng cao" / "Ẩn lọc nâng cao" — **chỉ đổi hiển thị**, không tìm lại, không xoá gì.
   *
   * Điều kiện đã nhập vẫn còn hiệu lực khi khối bị ẩn, khớp prototype: `matchesFilter()` đọc
   * thẳng giá trị input chứ không quan tâm panel đang mở hay đóng
   * (`shared/list-page-common.js` → `initAdvFilterAndTabs`, nút `btnToggleAdvFilter`).
   */
  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  /** Tìm nhanh (Enter hoặc nút kính lúp) — gộp luôn điều kiện lọc nâng cao nếu người dùng đã nhập. */
  handleSearch(): void {
    trimStringControls(this.quickForm);
    trimStringControls(this.filterForm);
    this.facade.search({ ...this.quickForm.getRawValue(), ...this.filterForm.getRawValue() });
  }

  /**
   * Nút "Tìm kiếm" trong khối lọc nâng cao — **giữ khối mở** sau khi tìm.
   *
   * ⚠ Cố ý LỆCH prototype: `btnAdvSearch` bên đó gọi `onSearch()` rồi `setAdvOpen(false)`
   * (`shared/list-page-common.js` §`initAdvFilterAndTabs`). Thu khối lại làm người dùng không
   * còn thấy 4 điều kiện vừa nhập trong khi kết quả lưới đã lọc theo chúng — phải bấm mở lại
   * mới biết đang lọc gì. hanx báo là lỗi 14/09; muốn thu thì bấm "Ẩn lọc nâng cao".
   */
  handleAdvancedSearch(): void {
    this.handleSearch();
  }

  /**
   * Nút Làm mới — xoá điều kiện lọc nâng cao, trả sort/trang về mặc định, **giữ** từ khoá tìm nhanh.
   *
   * ⚠ Cố ý LỆCH prototype (`btnAdvRefresh` → `clearFilters()` xoá cả `searchQuickText`):
   * md danh mục chốt "Làm mới chỉ xoá lọc nâng cao, không đụng ô tìm nhanh" — hanx báo lỗi 27/10.
   */
  handleReset(): void {
    this.clearAdvFilterForm();
    trimStringControls(this.quickForm);
    this.facade.resetFilter({ keyword: this.quickForm.getRawValue().keyword });
  }

  /** Xoá hết ô lọc (cả tìm nhanh) — dùng sau thêm mới / nhân bản. Nạp lại danh sách là việc của facade. */
  private clearFilterForms(): void {
    this.quickForm.reset({ keyword: '' });
    this.clearAdvFilterForm();
  }

  private clearAdvFilterForm(): void {
    this.filterForm.reset({ type: '', code: '', name: '', status: null });
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add', undefined, () => this.clearFilterForms());
  }

  handleView(row: ApDomain): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: ApDomain): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: ApDomain): void {
    this.facade.confirmDelete(row);
  }

  /**
   * Bản ghi **hết hiệu lực** (`STATUS = 0`) thì **ẩn** Sửa và Xóa, đồng thời đẩy "Nhân bản" ra
   * thẳng cột Thao tác.
   *
   * Xóa ở màn này là xoá **mềm** — `confirmDelete()` chỉ hạ `STATUS` về 0, nên bấm trên một dòng
   * đã hết hiệu lực là lượt gọi API không đổi gì. Sửa chặn theo: bản ghi đã ngừng hiệu lực không
   * được thay nội dung tại chỗ, cần dùng lại thì nhân bản thành bản ghi mới.
   *
   * Ẩn hẳn chứ không khoá (hanx chốt 14/09): nút xám kèm tooltip vẫn tốn chỗ trong cột và bắt
   * người dùng rê chuột mới biết vì sao bấm không được.
   *
   * Nút **Xem** giữ nguyên ở mọi dòng.
   */
  isInactive(row: ApDomain): boolean {
    return row.status !== this.activeStatus;
  }

  handleMenuAction(action: string, row: ApDomain): void {
    if (action === 'copy') {
      this.facade.openFormDialog('copy', row, () => this.clearFilterForms());
    }
  }

  /** Cột ngày: chuỗi ISO của backend -> `dd/MM/yyyy HH:mm:ss` (Rule §11.2). */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
