import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type OnInit,
  type TemplateRef,
  ViewChild,
  computed,
  effect,
  inject,
  linkedSignal,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmCheckboxComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmSelectbuttonComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
  type StatusType,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent, type RowActionMenuItem } from '@components/row-actions/row-actions.component';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { debounceTime, filter, map } from 'rxjs';
import { formatDate, toApiDate } from '@utils/format-date';
import {
  formatLogDateTime,
  incidentScopeKey,
  incidentTargetSummary,
  incidentStatusKey,
  logContentBadges,
  logPassed,
} from '../../constants/preservation-log.util';
import { formatNumber } from '@utils/format-number';
import { PreservationBookFormDialogComponent } from '../../components/preservation-book-form-dialog/preservation-book-form-dialog.component';
import { normalizeQtyKeyword } from '../../constants/preservation-qty.util';
import {
  QUALITY_PAGE_SIZE_OPTIONS,
  approvalBadgeStatus,
  getApprovalStatusLabel,
} from '../../../shared/constants/quality-common.const';
import type {
  QualityApprovalStatus,
  QualityDialogMode,
  QualityDialogResult,
  QualityOption,
} from '../../../shared/dto/quality-common.dto';
import { QualityOptionService, type WarehouseTreeNode } from '../../../shared/services/quality-option.service';
import {
  PRESERVATION_BOOK_MAX_LENGTH,
  PRESERVATION_BOOK_PERMISSION,
  PRESERVATION_BOOK_STATUS_DOMAIN,
  PRESERVATION_BOOK_STATUS_OPTIONS,
  PRESERVATION_CHECK_TYPE_DOMAIN,
  PRESERVATION_CHECK_TYPE_OPTIONS,
  PRESERVATION_CLUSTERS,
  PRESERVATION_LOG_PERMISSION,
  type PreservationCategoryRef,
  type PreservationCluster,
  clusterOfCategory,
  getCheckTypeLabel,
  sortCheckTypes,
  getLogStatusLabel,
  toStatusOptions,
  withAdhocCheckType,
} from '../../constants/preservation-book.const';
import type { PreservationBook, PreservationLog } from '../../dto/preservation-book.dto';
import { PreservationBookFacade } from '../../preservation-book.facade';
import { PreservationBookService } from '../../services/preservation-book.service';
import { keepSelectButtonValue } from '../../../shared/utils/select-button.util';
import { PRESERVATION_BOOK_LIST_COLUMNS, PRESERVATION_LOG_COLUMNS } from './preservation-book-list.const';

/**
 * Màn **Sổ theo dõi bảo quản** (Mẫu M05-HD) — danh sách + panel nhật ký bung inline.
 *
 * Bấm vào một DÒNG mở lưới **Nhật ký theo dõi bảo quản** ngay dưới bảng (đúng `#sotdInlineDetail`
 * của prototype, không rời danh sách) — mặc định luôn mở nhật ký của dòng đầu trang; bấm "Số sổ"
 * mới mở trang chi tiết. Trên cùng là thanh chọn cụm "Loại hàng" (Lương thực / Muối / Vật tư -
 * thiết bị) lọc danh sách theo nhóm hàng (đặc tả 30/09).
 *
 * Không có hàng tab trạng thái: sổ bảo quản chỉ đi qua Dự thảo → Chờ duyệt → Đã duyệt / Từ chối,
 * còn hàng tab dùng chung của phân hệ là Chờ ký / Đã ký — xem
 * {@link PRESERVATION_BOOK_STATUS_OPTIONS}. Trạng thái là ô ĐẦU TIÊN của khối lọc nâng cao (md dòng 16-17), nhãn lấy từ
 * danh mục dùng chung APPSTATUS.
 */
/** Ô tìm nhanh tìm realtime (md dòng 13): ngừng gõ chừng này mới gọi API, không bắn mỗi phím một lần. */
const QUICK_SEARCH_DEBOUNCE_MS = 300;

@Component({
  selector: 'dtnn-preservation-book-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmInputText,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmCheckboxComponent,
    CmmSelectbuttonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    BulkActionBarComponent,
    PreservationBookFormDialogComponent,
  ],
  templateUrl: './preservation-book-list.component.html',
  styleUrl: './preservation-book-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class PreservationBookListComponent implements OnInit {
  readonly facade = inject(PreservationBookFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly translate = inject(TranslateService);
  private readonly optionService = inject(QualityOptionService);
  private readonly service = inject(PreservationBookService);

  @ViewChild('bookLinkColTemplate', { static: true }) bookLinkColTemplate!: TemplateRef<unknown>;
  @ViewChild('qtyColTemplate', { static: true }) qtyColTemplate!: TemplateRef<unknown>;
  @ViewChild('importPeriodColTemplate', { static: true }) importPeriodColTemplate!: TemplateRef<unknown>;
  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  @ViewChild('logDateColTemplate', { static: true }) logDateColTemplate!: TemplateRef<unknown>;
  @ViewChild('logTextColTemplate', { static: true }) logTextColTemplate!: TemplateRef<unknown>;
  @ViewChild('logStatusColTemplate', { static: true }) logStatusColTemplate!: TemplateRef<unknown>;
  @ViewChild('logCheckTypeColTemplate', { static: true }) logCheckTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('logPerformerColTemplate', { static: true }) logPerformerColTemplate!: TemplateRef<unknown>;
  @ViewChild('logActionColTemplate', { static: true }) logActionColTemplate!: TemplateRef<unknown>;
  @ViewChild('logRowStatusColTemplate', { static: true }) logRowStatusColTemplate!: TemplateRef<unknown>;
  @ViewChild('logCancelReasonColTemplate', { static: true }) logCancelReasonColTemplate!: TemplateRef<unknown>;
  @ViewChild('logContentColTemplate', { static: true }) logContentColTemplate!: TemplateRef<unknown>;
  @ViewChild('logResultColTemplate', { static: true }) logResultColTemplate!: TemplateRef<unknown>;
  @ViewChild('logIncidentColTemplate', { static: true }) logIncidentColTemplate!: TemplateRef<unknown>;
  @ViewChild('logIncidentStatusColTemplate', { static: true }) logIncidentStatusColTemplate!: TemplateRef<unknown>;
  @ViewChild('logIncidentScopeColTemplate', { static: true }) logIncidentScopeColTemplate!: TemplateRef<unknown>;

  /** Ô của bảng nhật ký (đặc tả 21/10) — logic thuần ở `preservation-log.util`, dùng chung với trang chi tiết. */
  readonly logContentBadges = logContentBadges;
  readonly logPassed = logPassed;
  readonly incidentStatusKey = incidentStatusKey;
  readonly incidentScopeKey = incidentScopeKey;

  /** Dòng tóm tắt đối tượng có sự cố của Sổ Vật tư - thiết bị dưới ô tick "Xử lý sự cố" (md dòng 121); null = không hiện. */
  incidentSummary(row: PreservationLog): string | null {
    return incidentTargetSummary(row, (key, params) => this.translate.instant(key, params));
  }

  readonly pageSizeOptions = QUALITY_PAGE_SIZE_OPTIONS;
  /** Ô lọc Trạng thái: danh sách dự phòng ngay từ đầu, đổi sang nhãn của danh mục APPSTATUS khi nạp xong. */
  readonly statusOptions = signal<QualityOption<string>[]>(PRESERVATION_BOOK_STATUS_OPTIONS);
  readonly maxLength = PRESERVATION_BOOK_MAX_LENGTH;

  readonly clusters = PRESERVATION_CLUSTERS;

  readonly siteOptions = signal<QualityOption<number>[]>([]);
  readonly checkTypeOptions = signal<QualityOption<string>[]>(PRESERVATION_CHECK_TYPE_OPTIONS);
  readonly advancedFilterVisible = signal(false);

  /** Cụm "Loại hàng" đang chọn — mặc định Lương thực (đặc tả). */
  readonly activeCluster = signal<PreservationCluster>('LUONG_THUC');
  /** Giá trị hiển thị của thanh chọn cụm — đi theo `activeCluster`, chỉ lệch tạm khi chặn bỏ chọn. */
  readonly clusterPick = linkedSignal<PreservationCluster | null>(() => this.activeCluster());
  /** Toàn bộ loại hàng (kèm mã); null = chưa nạp xong (khi đó chưa lọc theo cụm được). */
  private readonly goodsCategories = signal<PreservationCategoryRef[] | null>(null);
  /** Bảng gán loại hàng → cụm (`PRESERVATION_CLUSTER`), khóa là mã loại hàng viết hoa. */
  private clusterAssignments = new Map<string, string>();

  columns: ColumnDefinition[][] = [];
  logColumns: ColumnDefinition[][] = [];
  selectedRows: PreservationBook[] = [];

  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];

  readonly quickForm = this.fb.group({ keyword: [''] });

  /**
   * Các ô lọc nâng cao theo THỨ TỰ md (dòng 16-25): Trạng thái → Số lô/ngăn/kho → Điểm kho dự trữ → Tên hàng → Loại kiểm
   * tra → Số lượng → Họ và tên thủ kho → Phương thức bảo quản → Thời gian nhập hàng (Từ ngày – Đến ngày). Giữ cùng thứ tự
   * với template. "Số lượng" là MỘT ô chữ, khớp chứa (không còn khoảng Từ – Đến).
   */
  readonly filterForm = this.fb.group({
    approvalStatus: [null as string | null],
    binName: [''],
    siteId: [null as number | null],
    goodsName: [''],
    checkType: [null as string | null],
    qty: [''],
    keeper: [''],
    preservationMethod: [''],
    fromDate: [null as Date | null],
    toDate: [null as Date | null],
  });

  /** Từ khóa của lần tìm gần nhất — để lần tìm tự động (gõ) bỏ qua khi từ khóa không đổi (vừa bấm Enter / × xong). */
  private lastSearchedKeyword = '';

  readonly logsPanelVisible = computed(() => !!this.facade.selectedRow());

  /**
   * Dòng của bảng sổ — ô chọn CHỈ bật với sổ Dự thảo (So-bao-quan.md dòng 27; tester TC_QLCL_STDBQ_0095): core
   * `cdtnn-table` khóa ô chọn của dòng có `disabled: true` (`isRowSelectable`), ô "chọn tất cả" chỉ chọn các dòng còn bật.
   */
  readonly tableRows = computed(() =>
    this.facade.list().map((row) => ({ ...row, disabled: !PRESERVATION_BOOK_PERMISSION.canDelete(row.approvalStatus) })),
  );

  /** Tiêu đề panel: "NHẬT KÝ THEO DÕI BẢO QUẢN — {Lô .../Ngăn .../Kho ...}". */
  readonly logsPanelLocation = computed(() => {
    const row = this.facade.selectedRow();
    const parts = [row?.lotName, row?.compartmentName, row?.buildingName].filter((part) => !!part);
    return parts.length ? parts.join(' / ') : (row?.bookNo ?? '—');
  });

  /** Tô dòng đang mở panel nhật ký — kể cả dòng đầu trang được mở sẵn. */
  readonly highlightSelected = (row: PreservationBook): boolean =>
    row?.id != null && row.id === this.facade.selectedRow()?.id;

  get allPlaceHolder(): string {
    return this.translate.instant('common.all');
  }

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Bỏ tick theo store: facade chỉ xóa `selectedIds` khi xóa hàng loạt xong — bấm Hủy thì giữ nguyên.
    effect(() => {
      if (!this.facade.selectedIds().length) {
        this.selectedRows = [];
      }
    });
    // Ô tìm nhanh tìm REALTIME (md dòng 13): ngừng gõ rồi mới gọi API. Bấm × cũng đi qua đây (xóa từ khóa phát valueChanges).
    // Bỏ qua khi từ khóa trùng lần tìm gần nhất — Enter / kính lúp / × đã tìm ngay rồi, khỏi gọi API lần hai.
    this.quickForm.controls.keyword.valueChanges
      .pipe(
        debounceTime(QUICK_SEARCH_DEBOUNCE_MS),
        map((value) => value ?? ''),
        filter((keyword) => keyword !== this.lastSearchedKeyword),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.handleSearch());
  }

  ngOnInit(): void {
    this.columns = PRESERVATION_BOOK_LIST_COLUMNS({
      bookLink: this.bookLinkColTemplate,
      qty: this.qtyColTemplate,
      importPeriod: this.importPeriodColTemplate,
      text: this.textColTemplate,
      logStatus: this.logStatusColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
    this.logColumns = PRESERVATION_LOG_COLUMNS({
      date: this.logDateColTemplate,
      checkType: this.logCheckTypeColTemplate,
      performer: this.logPerformerColTemplate,
      content: this.logContentColTemplate,
      result: this.logResultColTemplate,
      incident: this.logIncidentColTemplate,
      incidentStatus: this.logIncidentStatusColTemplate,
      incidentScope: this.logIncidentScopeColTemplate,
      text: this.logTextColTemplate,
      rowStatus: this.logRowStatusColTemplate,
      cancelReason: this.logCancelReasonColTemplate,
      action: this.logActionColTemplate,
    });
    this.loadFilterOptions();
    // Danh sách PHẢI chờ danh mục loại hàng: lọc theo cụm cần biết loại hàng nào thuộc cụm đang
    // chọn. Nạp lỗi thì vẫn hiện danh sách (không lọc cụm) thay vì để màn trắng.
    this.service
      .clusterSource()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: ({ categories, assignments }) => {
          this.clusterAssignments = assignments;
          this.goodsCategories.set(categories);
          this.handleSearch();
        },
        error: () => {
          this.goodsCategories.set(null);
          this.facade.init();
        },
      });
  }

  /** Loại hàng thuộc cụm đang chọn; null khi chưa có danh mục (không lọc theo cụm). */
  private clusterCategoryIds(): number[] | null {
    const categories = this.goodsCategories();
    if (!categories) {
      return null;
    }
    return categories
      .filter(
        (category) => clusterOfCategory(category.name, category.code, this.clusterAssignments) === this.activeCluster(),
      )
      .map((category) => category.id);
  }

  /** Bấm nút cụm. Bấm lại nút đang chọn thì nút tự bỏ chọn — giữ nguyên cụm cũ. */
  handleClusterPick(cluster: PreservationCluster | null | undefined): void {
    if (cluster == null) {
      keepSelectButtonValue(this.clusterPick, this.activeCluster());
      return;
    }
    this.handleClusterChange(cluster);
  }

  /** Đổi cụm ngay trong màn — lọc lại danh sách, panel nhật ký về bản ghi đầu trang. */
  handleClusterChange(cluster: PreservationCluster): void {
    if (cluster === this.activeCluster()) {
      return;
    }
    this.activeCluster.set(cluster);
    this.facade.setCluster(cluster);
    this.handleSearch();
  }

  /** Ô lọc "Điểm kho dự trữ" — chỉ nút cấp SITE, backend tự mở rộng xuống cây con. */
  private loadFilterOptions(): void {
    this.optionService
      .warehouseTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => this.siteOptions.set(collectSites(roots)),
        error: () => this.siteOptions.set([]),
      });
    // Trạng thái lấy từ Danh mục dùng chung `APPSTATUS` (md dòng 17); rỗng/lỗi thì giữ danh sách dự phòng đủ 5 trạng thái.
    this.optionService
      .domainOptions(PRESERVATION_BOOK_STATUS_DOMAIN, [])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.statusOptions.set(toStatusOptions(options)));
    // Loại kiểm tra lấy từ Danh mục dùng chung `STORAGE_CHECK` + "Đột xuất"; chưa khai thì dùng 6 giá trị của đặc tả.
    this.optionService
      .domainOptions(PRESERVATION_CHECK_TYPE_DOMAIN, PRESERVATION_CHECK_TYPE_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.checkTypeOptions.set(sortCheckTypes(withAdhocCheckType(options))));
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const filterValue = this.filterForm.getRawValue();
    const keyword = this.quickForm.getRawValue().keyword ?? '';
    this.lastSearchedKeyword = keyword;
    this.facade.search({
      keyword,
      goodsCategoryIds: this.clusterCategoryIds(),
      siteId: filterValue.siteId,
      binName: filterValue.binName,
      goodsName: filterValue.goodsName,
      checkType: filterValue.checkType,
      keeper: filterValue.keeper,
      qtyKeyword: normalizeQtyKeyword(filterValue.qty),
      preservationMethod: filterValue.preservationMethod,
      approvalStatus: (filterValue.approvalStatus as QualityApprovalStatus | null) ?? null,
      fromDate: toApiDate(filterValue.fromDate),
      toDate: toApiDate(filterValue.toDate),
    });
    this.selectedRows = [];
  }

  /**
   * Nút "Tìm kiếm" trong khối lọc nâng cao — áp điều kiện rồi ĐÓNG bảng lọc (So-bao-quan.md dòng 16: "Tìm kiếm (áp dụng
   * điều kiện rồi đóng bảng)"; tester 27/10). Điều kiện vẫn giữ trong form, mở lại bảng là thấy.
   */
  handleAdvancedSearch(): void {
    this.handleSearch();
    this.advancedFilterVisible.set(false);
  }

  handleReset(): void {
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      approvalStatus: null,
      binName: '',
      siteId: null,
      goodsName: '',
      checkType: null,
      qty: '',
      keeper: '',
      preservationMethod: '',
      fromDate: null,
      toDate: null,
    });
    // Đặt lại bộ lọc KHÔNG đổi cụm đang chọn: cụm là ngữ cảnh của màn, không phải điều kiện lọc.
    this.handleSearch();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.selectedRows = [];
    this.facade.changePage(event);
  }

  handleSelectionChange(rows: PreservationBook[]): void {
    this.selectedRows = rows ?? [];
    this.facade.setSelectedRows(this.selectedRows);
  }

  handleClearSelection(): void {
    this.selectedRows = [];
    this.facade.clearSelection();
  }

  handleBulkAction(key: string): void {
    if (key === 'delete') {
      this.facade.confirmBulkDelete();
    }
  }

  handleAdd(): void {
    this.facade.openCreate();
  }

  handleExport(): void {
    this.facade.exportList();
  }

  handleView(row: PreservationBook): void {
    this.facade.openView(row);
  }

  handleEdit(row: PreservationBook): void {
    this.facade.openUpdate(row);
  }

  handleDelete(row: PreservationBook): void {
    this.facade.requestDelete(row);
  }

  /** Bấm dòng → đổi panel nhật ký; bấm lại đúng dòng đang mở → đóng panel (đặc tả). */
  handleRowClick(row: Record<string, unknown>): void {
    const record = row as unknown as PreservationBook;
    if (record?.id != null) {
      this.facade.openLogs(record);
    }
  }

  /** Nhãn "Trạng thái sổ" của sổ đang mở ở panel nhật ký (md dòng 62): Chưa mở / Đã mở / Đã đóng. */
  readonly logsPanelStatus = computed(() => {
    const row = this.facade.selectedRow();
    return row ? (row.logStatus ?? 'chua-mo') : null;
  });
  readonly logsPanelStatusLabel = computed(() => getLogStatusLabel(this.logsPanelStatus()));

  /** "Thêm chi tiết sổ" (md dòng 63): chỉ hiện khi Trạng thái sổ = Đã mở. */
  readonly canAddLogToSelected = computed(() => PRESERVATION_LOG_PERMISSION.canAddLog(this.facade.selectedRow()));

  /**
   * Bấm "Thêm chi tiết sổ" → popup Ghi chép bảo quản của sổ đang mở. Chưa có bước quét/tải mã QR + đồng hồ 15 phút (anh Tú
   * 16/10: đang mô phỏng) — xem `PreservationBookFacade.openAddLog`.
   */
  handleAddLog(): void {
    const row = this.facade.selectedRow();
    if (row) {
      this.facade.openAddLog(row, this.checkTypeOptions());
    }
  }

  handleCloseLogs(): void {
    this.facade.closeLogs();
  }

  /** Nút In trong panel nhật ký — mở văn bản PDF M05-HD (có nút In trong popup). */
  handlePrintLogs(): void {
    const row = this.facade.selectedRow();
    if (row) {
      this.facade.openDocumentPreview(row);
    }
  }

  handleRowMenuAction(action: string, row: PreservationBook): void {
    if (action === 'view') {
      this.facade.openView(row);
    } else if (action === 'edit') {
      this.facade.openUpdate(row);
    } else if (action === 'delete') {
      this.facade.requestDelete(row);
    } else if (action === 'download') {
      this.facade.downloadDocument(row);
    } else if (action === 'close') {
      this.facade.confirmCloseBook(row);
    } else if (action === 'reopen') {
      this.facade.confirmReopenBook(row);
    }
  }

  /** Cache menu thao tác theo dòng — xem giải thích ở {@link rowMenuItems}. */
  private readonly rowMenuCache = new WeakMap<PreservationBook, { key: string; items: RowActionMenuItem[] }>();

  /**
   * Menu ⋮ của một dòng — PHẢI trả về CÙNG một mảng giữa các vòng change detection.
   *
   * Template gọi hàm này trong binding `[menuItems]`. Trả mảng mới mỗi lần gọi thì
   * `cdtnn-row-actions` vẽ lại liên tục: nút bị thay node giữa mousedown và mouseup nên CÚ BẤM
   * ĐẦU TIÊN bị mất (đúng lỗi đã gặp ở màn Quy trình kiểm tra kho 16/09). Cache theo chính đối
   * tượng dòng, chỉ dựng lại khi trạng thái duyệt, trạng thái sổ hoặc cờ chặn Mở lại sổ đổi.
   */
  /** Thao tác hiện thẳng ra cột (md dòng 43) — mảng hằng, tham chiếu ổn định cho `cdtnn-row-actions`. */
  readonly inlineRowActions: string[] = ['view', 'edit', 'delete'];

  rowMenuItems(row: PreservationBook): RowActionMenuItem[] {
    const key = `${row?.approvalStatus ?? ''}|${row?.logStatus ?? ''}|${row?.reopenBlocked ? 1 : 0}`;
    const cached = this.rowMenuCache.get(row);
    if (cached?.key === key) {
      return cached.items;
    }
    const items = this.buildRowMenuItems(row);
    this.rowMenuCache.set(row, { key, items });
    return items;
  }

  /**
   * Đặc tả 30/09: Xem chi tiết (mọi trạng thái) · Sửa · Xóa (chỉ Dự thảo) · Tải xuống · Đóng sổ/Mở lại sổ. "Mở lại sổ" ẩn khi
   * đã có sổ hiệu lực khác cho cùng lô + mặt hàng (md dòng 49).
   */
  private buildRowMenuItems(row: PreservationBook): RowActionMenuItem[] {
    const status = row?.approvalStatus ?? 'DuThao';
    const items: RowActionMenuItem[] = [
      { labelKey: 'qualityPreservationBook.action.viewDetail', icon: 'pi pi-eye', action: 'view' },
    ];
    if (PRESERVATION_BOOK_PERMISSION.canEdit(status)) {
      items.push({ labelKey: 'common.edit', icon: 'pi pi-pencil', action: 'edit' });
    }
    if (PRESERVATION_BOOK_PERMISSION.canDelete(status)) {
      items.push({ labelKey: 'common.delete', icon: 'pi pi-trash', action: 'delete' });
    }
    items.push({ labelKey: 'qualityPreservationBook.action.download', icon: 'pi pi-download', action: 'download' });
    if (PRESERVATION_LOG_PERMISSION.canClose(row)) {
      items.push({ labelKey: 'qualityPreservationBook.action.closeBook', icon: 'pi pi-lock', action: 'close' });
    }
    if (PRESERVATION_LOG_PERMISSION.canReopen(row)) {
      items.push({ labelKey: 'qualityPreservationBook.action.reopenBook', icon: 'pi pi-lock-open', action: 'reopen' });
    }
    return items;
  }

  /**
   * Dữ liệu truyền xuống TRANG chi tiết.
   *
   * `viewMode` của facade là nguồn duy nhất quyết định đang thêm / sửa / xem.
   */
  formData() {
    const viewMode = this.facade.viewMode();
    let mode: QualityDialogMode = 'view';
    if (viewMode === 'create') {
      mode = 'add';
    } else if (viewMode === 'update') {
      mode = 'edit';
    }
    return {
      mode,
      editData: this.facade.editingRow() ?? undefined,
      // Cụm đang chọn = cụm của sổ đang mở — popup Nhập kết quả xử lý sự cố (CHI TIẾT SỔ) cần để biết có khối Phụ kiện không.
      cluster: this.activeCluster(),
    };
  }

  handleFormSaved(result: QualityDialogResult<PreservationBook>): void {
    this.facade.handleFormSaved(result);
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || '—';
  }

  /** Ngày kiểm tra của một lần ghi — có cả giờ (dd/MM/yyyy HH:mm). */
  displayDateTime(value?: string | null): string {
    return formatLogDateTime(value) || '—';
  }

  checkTypeLabel(value?: string | null): string {
    return this.checkTypeOptions().find((option) => option.value === value)?.label ?? (getCheckTypeLabel(value) || '—');
  }

  logStatusLabel(value?: string | null): string {
    return getLogStatusLabel(value) || '—';
  }

  /** Đã mở = xanh, Đã đóng = xám, Chưa mở = trung tính — dùng token badge có sẵn, không tự đặt màu. */
  logStatusBadge(value?: string | null): StatusType {
    if (value === 'da-mo') {
      return approvalBadgeStatus('DaDuyet');
    }
    return approvalBadgeStatus(value === 'da-dong' ? 'DaHuy' : 'DuThao');
  }

  /** Cột "Số lượng" — kèm đơn vị, rỗng hiện "—" theo đặc tả. */
  displayQty(row: PreservationBook): string {
    if (row?.qty == null) {
      return '—';
    }
    const qty = formatNumber(row.qty);
    return row.uom ? `${qty} ${row.uom}` : qty;
  }

  /**
   * Cột "Thời gian nhập" — "dd/mm/yyyy - dd/mm/yyyy" (So-bao-quan.md dòng 37; tester TC_QLCL_STDBQ_0051); chỉ có một
   * ngày thì hiện đúng ngày đó; trống cả hai hiện "—".
   */
  displayImportPeriod(row: PreservationBook): string {
    const dates = [formatDate(row?.importFromDate, false), formatDate(row?.importToDate, false)].filter((d) => !!d);
    return dates.length ? dates.join(' - ') : '—';
  }

  displayText(value?: string | null): string {
    return (value ?? '').trim() || '—';
  }

  approvalLabel(value?: string | null): string {
    return getApprovalStatusLabel(value) || '—';
  }

  approvalBadge(value?: string | null): StatusType {
    return approvalBadgeStatus(value);
  }

  logKey(row: PreservationLog): number | string {
    return row?.id ?? `${row?.logDate ?? ''}-${row?.content ?? ''}`;
  }
}

/** Các nút cấp Điểm kho của cây kho, phẳng hóa cho ô select lọc. */
function collectSites(roots: WarehouseTreeNode[]): QualityOption<number>[] {
  const options: QualityOption<number>[] = [];
  const walk = (node: WarehouseTreeNode): void => {
    if (node.whLevel === 'SITE') {
      options.push({ value: node.id, label: node.name });
    }
    for (const child of node.children ?? []) {
      walk(child);
    }
  };
  for (const root of roots ?? []) {
    walk(root);
  }
  return options;
}
