import { ChangeDetectionStrategy, Component, inject, OnInit, signal, TemplateRef, ViewChild } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import { TranslatePipe } from '@ngx-translate/core';
import {
  CDTNNPaginatorModule,
  CDTNNPaginatorState,
  CDTNNTableModule,
  ColumnDefinition,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  StatusType,
} from '@cdtnn-core/ui';
import { RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { formatDate } from '@utils/format-date';
import { trimStringControls } from '@utils/trim-string-controls';
import { ProcessListFacade } from '../../process-list.facade';
import { WfDraft, WfDraftStatus } from '../../dto/process-list.dto';
import {
  WF_DRAFT_MAX_LENGTH,
  WF_DRAFT_PAGE_SIZE_OPTIONS,
  WF_DRAFT_STATUS_BADGE,
} from '../../constants/process-list.const';
import { PROCESS_LIST_COLUMNS } from './process-list.const';

/**
 * "Đồng bộ" là nút thứ 4 ⇒ nằm trong menu ⋮ (Rule §11.1, hanx chốt 02/10: chỉ 3 nút hiện thẳng,
 * từ nút thứ 4 đẩy vào ⋮). 2 mảng hằng cấp module để tham chiếu không đổi giữa các vòng change
 * detection — `cdtnn-row-actions` cache menu theo tham chiếu, dựng mảng mới trong template là phải
 * bấm 2 lần mới chọn được.
 */
const DEPLOY_MENU: RowActionMenuItem[] = [
  { labelKey: 'workflow.action.deploy', icon: 'pi pi-cloud-upload', action: 'deploy' },
];
/** Đã đồng bộ (PUBLISHED) hoặc đang đồng bộ: vẫn hiện mục nhưng khoá. */
const DEPLOY_MENU_LOCKED: RowActionMenuItem[] = [{ ...DEPLOY_MENU[0], disabled: true }];

/**
 * Màn "Thiết kế quy trình" — bố cục theo `ap-domain-list`: một card, hàng tiêu đề có ô tìm nhanh
 * (mã HOẶC tên) + Lọc nâng cao + Thêm mới; khối lọc nâng cao ẩn mặc định; cột Thao tác dùng
 * `cdtnn-row-actions`.
 *
 * Thêm mới / Chỉnh sửa / Xem mở **trang** designer (không phải dialog), điều khiển bằng query param
 * `?mode=create|update|detail&id={processKey}` — xem `ProcessListFacade.openCreate/openUpdate/openDetail`.
 *
 * Click 1 dòng chỉ CHỌN (tô nền), không mở designer.
 */
@Component({
  selector: 'cdtnn-process-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
  ],
  templateUrl: './process-list.component.html',
  styleUrl: './process-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ProcessListComponent implements OnInit {
  readonly facade = inject(ProcessListFacade);
  private readonly fb = inject(FormBuilder);

  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = WF_DRAFT_PAGE_SIZE_OPTIONS;
  readonly maxLength = WF_DRAFT_MAX_LENGTH;
  readonly deployMenu = DEPLOY_MENU;
  readonly deployMenuLocked = DEPLOY_MENU_LOCKED;

  /** Rule §11.10: mở màn ở chế độ tìm nhanh; bấm "Lọc nâng cao" mới hiện khối điều kiện. */
  readonly advancedFilterVisible = signal(false);

  /** Ô tìm nhanh — backend quét gộp Mã OR Tên (`WfDraftSpecification.hasKeyword`). */
  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    code: [''],
    name: [''],
    draftStatus: [null as WfDraftStatus | null],
  });

  columns: ColumnDefinition[][] = [];

  /** Tô nền dòng đang chọn — dùng cơ chế sẵn có của cdtnn-table, không tự gắn class. */
  readonly highlightSelected = (rowData: WfDraft): boolean =>
    !!rowData?.processKey && rowData.processKey === this.facade.selectedKey();

  /**
   * KHÔNG gọi `facade.destroy()` khi component này huỷ: mở designer là huỷ nó (`@if` ở
   * `ProcessPageComponent`), reset ở đây thì Quay lại mất trang/dòng chọn. Reset khi rời hẳn màn
   * do `ProcessPageComponent` lo.
   */
  ngOnInit(): void {
    this.columns = PROCESS_LIST_COLUMNS(this.statusColTemplate, this.dateColTemplate, this.actionColTemplate);
    this.restoreFilterForms();
    this.facade.init();
  }

  /**
   * Component dựng mới sau khi Quay lại từ designer ⇒ form trống; nạp lại điều kiện facade còn giữ,
   * không thì ô lọc trống mà lưới vẫn lọc theo từ khoá cũ. Đang có điều kiện nâng cao thì mở sẵn khối
   * đó để người dùng thấy lưới đang lọc theo gì.
   */
  private restoreFilterForms(): void {
    const criteria = this.facade.criteria();
    this.quickForm.reset({ keyword: criteria.keyword ?? '' });
    this.filterForm.reset({
      code: criteria.code ?? '',
      name: criteria.name ?? '',
      draftStatus: criteria.draftStatus ?? null,
    });
    this.advancedFilterVisible.set(!!(criteria.code || criteria.name || criteria.draftStatus));
  }

  /** Chỉ đổi hiển thị — không tìm lại, không xoá điều kiện đã nhập (giống ap-domain). */
  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  badgeFor(status?: WfDraftStatus | null): StatusType {
    return WF_DRAFT_STATUS_BADGE[status ?? 'DRAFT'] ?? WF_DRAFT_STATUS_BADGE.DRAFT;
  }

  statusLabelKey(status?: WfDraftStatus | null): string {
    return `workflow.status.${status ?? 'DRAFT'}`;
  }

  /** Tìm nhanh (Enter / kính lúp) — gộp luôn điều kiện lọc nâng cao nếu đã nhập. */
  handleSearch(): void {
    trimStringControls(this.quickForm);
    trimStringControls(this.filterForm);
    this.facade.search({ ...this.quickForm.getRawValue(), ...this.filterForm.getRawValue() });
  }

  /** Nút "Tìm kiếm" của khối lọc nâng cao — giữ khối mở sau khi tìm (cùng chốt với ap-domain 14/09). */
  handleAdvancedSearch(): void {
    this.handleSearch();
  }

  /** Xoá HẾT điều kiện, kể cả từ khoá tìm nhanh, trả sort/trang về mặc định. */
  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({ code: '', name: '', draftStatus: null });
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleRowClick(row: Record<string, unknown>): void {
    this.facade.selectRow(row as unknown as WfDraft);
  }

  handleAdd(): void {
    this.facade.openCreate();
  }

  handleView(row: WfDraft): void {
    this.facade.openDetail(row);
  }

  handleEdit(row: WfDraft): void {
    this.facade.openUpdate(row);
  }

  handleDelete(row: WfDraft): void {
    this.facade.confirmDelete(row);
  }

  handleMenuAction(action: string, row: WfDraft): void {
    if (action === 'deploy') {
      this.facade.deploy(row);
    }
  }

  /** Cột ngày: chuỗi ISO của backend -> `dd/MM/yyyy HH:mm:ss` (Rule §11.2). */
  displayDate(value?: string | null): string {
    return formatDate(value, true);
  }
}
