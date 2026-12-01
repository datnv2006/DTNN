import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  ElementRef,
  Injector,
  type OnInit,
  afterNextRender,
  type TemplateRef,
  ViewChild,
  computed,
  effect,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  StatusBadgeDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { ActivatedRoute } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { Subject, debounceTime, distinctUntilChanged } from 'rxjs';
import {
  QUALITY_APPLY_SCOPE_OPTIONS,
  QUALITY_PAGE_SIZE_OPTIONS,
  QUALITY_STATUS,
  QUALITY_STATUS_OPTIONS,
} from '../../../shared/constants/quality-common.const';
import { GoodsFilterTreeComponent } from '../../../shared/components/goods-filter-tree/goods-filter-tree.component';
import {
  type GoodsFilterNode,
  buildGoodsFilterTree,
  findGoodsNode,
  isLeafGoods,
  leafGoodsIds,
} from '../../../shared/utils/goods-filter-tree.util';
import type { QualityOption, QualityDialogResult } from '../../../shared/dto/quality-common.dto';
import { QualityOptionService } from '../../../shared/services/quality-option.service';
import {
  CRITERIA_GOODS_SCOPE,
  CRITERIA_WAREHOUSE_PAGE_SIZE_OPTIONS,
  CRITERIA_WAREHOUSE_SCOPE,
  QUALITY_CRITERIA_MAX_LENGTH,
  QUALITY_DOMAIN_TYPE,
  type QualityCriteriaScopeConfig,
  criteriaDisplayCode,
  formatPreservationMethodsCell,
} from '../../constants/quality-criteria.const';
import type {
  QualityCriteriaFormData,
  QualityCriteriaItem,
  QualityCriteriaSet,
} from '../../dto/quality-criteria.dto';
import { QualityCriteriaFacade } from '../../quality-criteria.facade';
import { QUALITY_CRITERIA_ITEM_COLUMNS, QUALITY_CRITERIA_LIST_COLUMNS } from './criteria-list.const';
import { CriteriaFormComponent } from '../../components/criteria-form/criteria-form.component';
import { CriteriaDetailComponent } from '../criteria-detail/criteria-detail.component';

/** Độ trễ lọc trực tiếp khi gõ ô tìm nhanh — đủ để không bắn một request mỗi phím. */
const QUICK_SEARCH_DEBOUNCE_MS = 300;

/**
 * Màn danh sách **bộ chỉ tiêu** — phục vụ CẢ HAI mục menu:
 *   `/quality/chi-tieu-chat-luong` (nhóm `HANG`) và `/quality/chi-tieu-kho` (nhóm `KHO`).
 *
 * Route truyền `data.warehouseScope` để chọn cấu hình; không tách 2 component vì hai màn chỉ khác
 * `criteriaGroup`, một cột bảng và hai ô form (xem `QualityCriteriaScopeConfig`).
 *
 * Hai lối vào bám prototype (`Danh-muc-chi-tieu-chat-luong/script.js`):
 *  - Bấm **Mã bộ chỉ tiêu** hoặc icon 👁 → trang Xem chi tiết (`viewBoChiTieu`).
 *  - Bấm **bất kỳ đâu khác trên dòng** → panel "Danh sách chỉ tiêu" bung dưới bảng
 *    (`openChiTieuConPanel`); vào màn tự mở bộ đầu tiên (`autoSelectFirstRow`, xử lý ở facade).
 */
@Component({
  selector: 'dtnn-criteria-list',
  standalone: true,
  imports: [
    CommonModule,
    CmmSearchInputComponent,
    ReactiveFormsModule,
    TranslatePipe,
    CmmHeadingDirective,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    BulkActionBarComponent,
    CriteriaFormComponent,
    CriteriaDetailComponent,
    GoodsFilterTreeComponent,
  ],
  templateUrl: './criteria-list.component.html',
  styleUrl: './criteria-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class CriteriaListComponent implements OnInit {
  readonly facade = inject(QualityCriteriaFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  private readonly route = inject(ActivatedRoute);
  private readonly translate = inject(TranslateService);
  private readonly optionService = inject(QualityOptionService);
  private readonly host = inject(ElementRef<HTMLElement>);
  private readonly injector = inject(Injector);

  @ViewChild('codeColTemplate', { static: true }) codeColTemplate!: TemplateRef<unknown>;
  @ViewChild('applyScopeColTemplate', { static: true }) applyScopeColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('methodsColTemplate', { static: true }) methodsColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;
  @ViewChild('itemActionColTemplate', { static: true }) itemActionColTemplate!: TemplateRef<unknown>;

  /** Cấu hình màn — gán trong `ngOnInit` từ `route.snapshot.data`. */
  scope: QualityCriteriaScopeConfig = CRITERIA_GOODS_SCOPE;

  /** Mặc định cỡ trang của phân hệ; màn kho đổi sang bộ có 6 dòng trong `ngOnInit`. */
  pageSizeOptions = QUALITY_PAGE_SIZE_OPTIONS;
  readonly maxLength = QUALITY_CRITERIA_MAX_LENGTH;
  /** Trạng thái — Danh mục dùng chung `CATSTATUS`, rơi về 2 mốc cố định nếu chưa khai. */
  readonly statusOptions = signal<QualityOption<number>[]>(QUALITY_STATUS_OPTIONS);
  readonly activeStatus = QUALITY_STATUS.ACTIVE;

  readonly goodsCategoryOptions = signal<QualityOption<number>[]>([]);
  /** Điều kiện áp dụng — Danh mục dùng chung `DKAPDUNG`, rơi về 2 mã của prototype nếu chưa khai. */
  readonly applyScopeOptions = signal<QualityOption<string>[]>(QUALITY_APPLY_SCOPE_OPTIONS);
  readonly advancedFilterVisible = signal(false);

  columns: ColumnDefinition[][] = [];
  itemColumns: ColumnDefinition[][] = [];
  /** Cột khung chỉ tiêu con của bộ Hết hiệu lực: chỉ xem nên bỏ hẳn cột Thao tác (md). */
  itemColumnsReadOnly: ColumnDefinition[][] = [];
  selectedRows: QualityCriteriaSet[] = [];

  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];

  readonly quickForm = this.fb.group({ keyword: [''] });

  readonly filterForm = this.fb.group({
    goodsCategoryId: [null as number | null],
    applyScope: [null as string | null],
    status: [null as number | null],
  });

  // ----- Cây Loại hàng → Tên hàng (chỉ màn bật `scope.goodsTree`) -------------------------------

  readonly treeNodes = signal<GoodsFilterNode[]>([]);
  readonly treeLoading = signal(false);
  /** Node đang chọn trên cây — quyết định bộ lọc theo hàng VÀ việc nút Thêm mới có bật không. */
  readonly selectedNode = signal<GoodsFilterNode | null>(null);

  /**
   * Thêm mới: màn có cây chỉ bật khi đang chọn tên hàng CẤP CUỐI (md: chọn cấp cha → disable kèm gợi ý). Bộ chỉ tiêu
   * gắn đúng 1 tên hàng nên node cha không đủ thông tin để tạo.
   */
  readonly canAdd = computed(() => !this.scope.goodsTree || isLeafGoods(this.selectedNode()));

  /** Ô tìm nhanh "gõ tới đâu lọc tới đó" (tài liệu nghiệp vụ) — gom phím rồi mới tìm. */
  private readonly quickSearch$ = new Subject<string>();

  /** Panel chỉ tiêu con chỉ hiện khi đang chọn một bộ. */
  readonly itemsPanelVisible = computed(() => !!this.facade.selectedSet());

  /**
   * Dữ liệu bảng, dòng đang mở panel chỉ tiêu con được gắn class tô nền — prototype `is-row-selected`.
   *
   * `cdtnn-table` tự đặt `tdCustomClasses` của dòng lên TỪNG ô (kể cả cột Thao tác đang ghim), nên
   * không phải viết template dòng riêng. Chỉ sao chép dòng được chọn; các dòng khác giữ nguyên tham
   * chiếu để checkbox chọn nhiều (so theo `dataKey: 'id'`) không bị ảnh hưởng.
   */
  readonly tableRows = computed(() => {
    const selectedId = this.facade.selectedSet()?.id;
    return this.facade
      .list()
      .map((row) => (row.id === selectedId ? { ...row, tdCustomClasses: 'criteria-list__row--selected' } : row));
  });

  /** Bộ hết hiệu lực chỉ được XEM — ẩn nút thêm chỉ tiêu con, giống prototype. */
  readonly selectedSetEditable = computed(() => this.isEditable(this.facade.selectedSet()));

  /** Nút × xóa từ khóa — chỉ hiện khi ô tìm nhanh có chữ (prototype `toggleQuickClearBtn`). */
  readonly hasKeyword = signal(false);

  get allPlaceHolder(): string {
    return this.translate.instant('common.all');
  }

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    this.quickSearch$
      .pipe(debounceTime(QUICK_SEARCH_DEBOUNCE_MS), distinctUntilChanged(), takeUntilDestroyed())
      .subscribe(() => this.handleSearch());
    // Bỏ tick theo store: facade chỉ xóa `selectedIds` khi xóa hàng loạt xong — bấm Hủy thì giữ nguyên.
    effect(() => {
      if (!this.facade.selectedIds().length) {
        this.selectedRows = [];
      }
    });
  }

  ngOnInit(): void {
    this.scope = this.route.snapshot.data['warehouseScope'] ? CRITERIA_WAREHOUSE_SCOPE : CRITERIA_GOODS_SCOPE;
    this.columns = QUALITY_CRITERIA_LIST_COLUMNS(
      {
        code: this.codeColTemplate,
        applyScope: this.applyScopeColTemplate,
        date: this.dateColTemplate,
        methods: this.methodsColTemplate,
        status: this.statusColTemplate,
        action: this.actionColTemplate,
      },
      this.scope.warehouseScope,
    );
    this.itemColumns = QUALITY_CRITERIA_ITEM_COLUMNS(
      { action: this.itemActionColTemplate },
      this.scope.warehouseScope,
    );
    this.itemColumnsReadOnly = QUALITY_CRITERIA_ITEM_COLUMNS({}, this.scope.warehouseScope, true);
    if (this.scope.goodsTree) {
      this.pageSizeOptions = CRITERIA_WAREHOUSE_PAGE_SIZE_OPTIONS;
    }
    this.facade.configure(this.scope);
    this.loadFilterOptions();
    if (this.scope.goodsTree) {
      this.loadTree();
    }

    this.quickForm.controls.keyword.valueChanges
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        const keyword = (value ?? '').trim();
        this.hasKeyword.set(keyword.length > 0);
        this.quickSearch$.next(keyword);
      });
  }

  /**
   * Nạp cây rồi tự chọn Loại hàng gốc đầu tiên (md). Facade không tải ngay ở màn có cây nên PHẢI gọi `handleSearch()`
   * ở cả nhánh lỗi/rỗng — nếu không bảng không bao giờ có dữ liệu khi cây hỏng.
   */
  private loadTree(): void {
    this.treeLoading.set(true);
    this.optionService
      .goodsTree()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (roots) => {
          const tree = buildGoodsFilterTree(roots);
          this.treeNodes.set(tree);
          this.treeLoading.set(false);
          this.handleNodeSelected(tree[0] ?? null);
        },
        error: () => {
          this.treeNodes.set([]);
          this.treeLoading.set(false);
          this.handleSearch();
        },
      });
  }

  /** Bấm node cây → lọc bảng theo node (node cha gộp lá con) và chọn lại dòng đầu tiên. */
  handleNodeSelected(node: GoodsFilterNode | null): void {
    this.selectedNode.set(node);
    // Ô lọc Loại hàng đang chọn loại khác nhánh cây thì 2 điều kiện loại trừ nhau → đổi ô lọc theo cây (đang "Tất cả"
    // thì giữ nguyên).
    const categoryControl = this.filterForm.controls.goodsCategoryId;
    if (node && categoryControl.value != null && categoryControl.value !== node.categoryId) {
      categoryControl.setValue(node.categoryId);
    }
    this.selectedRows = [];
    this.facade.clearSelection();
    this.handleSearch();
  }

  private loadFilterOptions(): void {
    this.optionService
      .goodsCategories()
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (options) => this.goodsCategoryOptions.set(options),
        error: () => this.goodsCategoryOptions.set([]),
      });
    this.optionService
      .domainOptions(QUALITY_DOMAIN_TYPE.APPLY_SCOPE, QUALITY_APPLY_SCOPE_OPTIONS)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => this.applyScopeOptions.set(options));
    // CODE của CATSTATUS là chuỗi '1'/'0', còn ô lọc gửi số như cột `STATUS` — đổi kiểu, bỏ mã không phải số.
    this.optionService
      .domainOptions(QUALITY_DOMAIN_TYPE.CAT_STATUS, [])
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((options) => {
        const numeric = options
          .map((o) => ({ value: Number(o.value), label: o.label }))
          .filter((o) => !Number.isNaN(o.value));
        if (numeric.length) {
          this.statusOptions.set(numeric);
        }
      });
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    this.facade.search({
      ...this.quickForm.getRawValue(),
      ...this.filterForm.getRawValue(),
      // `undefined` = không lọc theo cây (màn không có cây, hoặc cây rỗng/lỗi); mảng rỗng = node không có hàng nào.
      goodsIds: this.scope.goodsTree && this.selectedNode() ? leafGoodsIds(this.selectedNode()) : undefined,
    });
  }

  /** md: nút Tìm kiếm của bảng lọc nâng cao "áp dụng điều kiện rồi đóng bảng". */
  handleAdvancedSearch(): void {
    this.advancedFilterVisible.set(false);
    // Lọc Loại hàng khác nhánh đang chọn trên cây thì 2 điều kiện loại trừ nhau → bảng trống. Cây chuyển sang đúng
    // Loại hàng đó (đã cùng loại thì giữ node đang chọn); `handleNodeSelected` tự tìm lại.
    const categoryId = this.filterForm.controls.goodsCategoryId.value;
    if (this.scope.goodsTree && categoryId != null && this.selectedNode()?.categoryId !== categoryId) {
      const categoryNode = findGoodsNode(this.treeNodes(), `C:${categoryId}`);
      if (categoryNode) {
        this.handleNodeSelected(categoryNode);
        return;
      }
    }
    this.handleSearch();
  }

  handleReset(): void {
    // `emitEvent: false` để không kích live-search một lần thừa — `resetFilter()` bên dưới tự nạp.
    this.quickForm.reset({ keyword: '' }, { emitEvent: false });
    this.hasKeyword.set(false);
    this.filterForm.reset({ goodsCategoryId: null, applyScope: null, status: null });
    this.facade.closeItemsPanel();
    this.facade.resetFilter();
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.selectedRows = [];
    this.facade.changePage(event);
  }

  handleSelectionChange(rows: QualityCriteriaSet[]): void {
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
    if (!this.canAdd()) {
      return;
    }
    this.facade.openCreate();
  }

  handleExport(): void {
    this.facade.exportList();
  }

  /** Nút "Nhập từ file" → popup kéo-thả/chọn file kèm link Tải file mẫu (prototype `openImportModal`). */
  handleImport(): void {
    this.facade.openImportDialog();
  }

  /** Icon 👁 hoặc bấm Mã bộ chỉ tiêu → trang Xem chi tiết (chỉ đọc). */
  handleView(row: QualityCriteriaSet): void {
    this.facade.openView(row);
  }

  /**
   * Bấm vào BẤT KỲ đâu trên dòng (trừ ô mã, checkbox, cột Thao tác) → chọn bộ và bung panel
   * "Danh sách chỉ tiêu" ngay dưới bảng — đúng `bindRowClickDelegation` của prototype.
   *
   * Bảng phát `Record<string, unknown>` chứ không phải kiểu dòng; ép kiểu tại đây thay vì đổi
   * chữ ký `handleOpenItems` để phần còn lại của màn vẫn giữ kiểu chặt.
   */
  handleRowClick(row: Record<string, unknown>): void {
    const record = row as unknown as QualityCriteriaSet;
    if (record?.id != null) {
      this.facade.openItemsPanel(record);
      // md: bấm dòng thì mở bảng chỉ tiêu "và cuộn tới bảng". Chỉ ở lần bấm của người dùng — tự chọn dòng đầu sau
      // tìm/lọc thì KHÔNG cuộn (md), nên không đặt ở facade. Chờ panel render xong mới cuộn.
      afterNextRender(
        () =>
          this.host.nativeElement
            .querySelector('.criteria-list__items-panel')
            ?.scrollIntoView({ behavior: 'smooth', block: 'start' }),
        { injector: this.injector },
      );
    }
  }

  handleEdit(row: QualityCriteriaSet): void {
    this.facade.openUpdate(row);
  }

  handleDelete(row: QualityCriteriaSet): void {
    this.facade.confirmDelete(row);
  }

  /** Dữ liệu truyền xuống trang form thêm/sửa. */
  formData(): QualityCriteriaFormData {
    const node = this.selectedNode();
    return {
      mode: this.facade.viewMode() === 'create' ? 'add' : 'edit',
      goodsTree: this.scope.goodsTree,
      warehouseScope: this.scope.warehouseScope,
      criteriaGroup: this.scope.fixedGroup,
      editData: this.facade.editingRow() ?? undefined,
      // Form khoá Mã/Loại hàng/Tên hàng theo tên hàng cấp cuối đang chọn trên cây.
      goodsNode:
        this.scope.goodsTree && node && isLeafGoods(node)
          ? {
              goodsId: node.id,
              goodsCode: node.code,
              goodsName: node.name,
              categoryId: node.categoryId,
              categoryName: node.categoryName,
            }
          : undefined,
    };
  }

  handleFormSaved(result: QualityDialogResult<QualityCriteriaSet>): void {
    this.facade.handleFormSaved(result);
  }

  handleFormCancelled(): void {
    this.facade.cancelForm();
  }

  handleCloseItems(): void {
    this.facade.closeItemsPanel();
  }

  handleAddItem(): void {
    this.facade.openItemDialog('add');
  }

  handleEditItem(row: QualityCriteriaItem): void {
    this.facade.openItemDialog('edit', row);
  }

  handleDeleteItem(row: QualityCriteriaItem): void {
    this.facade.confirmDeleteItem(row);
  }

  /** `yyyy-MM-dd` của backend -> `dd/MM/yyyy` để hiển thị. */
  displayDate(value?: string | null): string {
    return formatDate(value, false);
  }

  /** Nhãn Điều kiện áp dụng tra theo danh mục đang nạp (mã lạ thì hiện nguyên mã). */
  displayApplyScope(value?: string | null): string {
    if (!value) {
      return '';
    }
    return this.applyScopeOptions().find((o) => o.value === value)?.label ?? value;
  }

  /** "Mã bộ chỉ tiêu" người dùng thấy: Mã hàng DTQG của tên hàng (cả hai màn). */
  displayCode(row?: QualityCriteriaSet | null): string {
    return row ? criteriaDisplayCode(row) : '';
  }

  displayMethods(value?: string[] | null): string {
    return formatPreservationMethodsCell(value);
  }

  /** Chỉ bộ còn hiệu lực mới cho sửa/xóa — hết hiệu lực chỉ xem, giống các màn danh mục khác. */
  isEditable(row?: QualityCriteriaSet | null): boolean {
    return row?.status === QUALITY_STATUS.ACTIVE;
  }
}
