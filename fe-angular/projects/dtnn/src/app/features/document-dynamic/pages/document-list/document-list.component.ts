import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  ChangeDetectorRef,
  Component,
  computed,
  DestroyRef,
  effect,
  inject,
  OnInit,
  signal,
  TemplateRef,
  untracked,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmInputText,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTabComponent,
  CmmTabListComponent,
  CmmTabsComponent,
  type ColumnDefinition,
  StatusBadgeDirective,
  type StatusType,
} from '@cdtnn-core/ui';
import { type BulkAction, BulkActionBarComponent } from '@components/bulk-action-bar/bulk-action-bar.component';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { ProcessMenuService } from '@core/services/process-menu.service';
import { ApDomain } from '@features/category/ap-domain/dto/ap-domain.dto';
import { ApDomainService } from '@features/category/ap-domain/services/ap-domain.service';
import { DocType, DocTypeListCol } from '@features/category/doc-type/dto/doc-type.dto';
import { DocTypeService } from '@features/category/doc-type/services/doc-type.service';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { finalize, Subscription } from 'rxjs';
import { ProcessContextBarComponent } from '../../components/process-context-bar/process-context-bar.component';
import { DocHeaderDto, DocHeaderPageResponse, DocHeaderSearchParams, ProcessStepDoc } from '../../dto/document-dynamic.dto';
import { DocumentDynamicService } from '../../services/document-dynamic.service';
import { DocumentSavedNotifier } from '../../services/document-saved-notifier.service';
import { DocumentListActionsService, type DocumentRowAction } from '../../services/document-list-actions.service';
import { ProcessContextStore } from '../../services/process-context.store';
import {
  canCreateInList,
  DOCUMENT_APPROVAL_STATUS,
  DOCUMENT_APPROVAL_STATUS_OPTIONS,
  DOCUMENT_EXECUTION_STATUS,
  DOCUMENT_EXECUTION_STATUS_LABELS,
  DOCUMENT_LIST_COLUMNS,
  canBulkDeleteInList,
  cellMaxCharsFor,
  isBulkDeletableStatus,
  listCellFallbackKey,
  listColumnHeader,
  STATUS_TABS,
  statusTabsEnabled,
  pageSizeOptionsFor,
  truncateCell,
  DOCUMENT_LIST_TAIL_COLUMNS,
  DOCUMENT_YEAR_OPTIONS,
  isStatusListCol,
  isProcessedAtListCol,
} from './document-list.const';
import { formatDateTimeDisplay } from '../../utils/datetime-field.util';
import { isGroupedNumberKey, isPlainNumberText } from '../../utils/document-form-layout.util';
import {
  cancelReservedForOther,
  currentUsername,
  type DocumentRowActionSet,
  getRowActionSet,
  isImportDecisionApprovalOpen,
} from './document-list-row-actions';
import { TokenService } from '@core/services/token.service';
import {
  defaultListColumns,
  documentFieldFilters,
  documentFilterDefinitions,
  type DocumentFilterValue,
  quickSearchFieldNames,
} from './document-list-config';

export type DocumentDirection = 'import' | 'export';

/** Giá trị phát ra từ p-tabs (`value` của tab đang chọn). */
type TabChangeValue = string | number | undefined;

/** `AP_DOMAIN.TYPE` của nhóm chứng từ (tab cấp 1) — xem `DOC_TYPE.DOC_GROUP`. */
const DOC_GROUP_DOMAIN_TYPE = 'DOC_GROUP';

/** Mã nhóm giả cho bước quy trình mà loại chứng từ chưa gán `DOC_GROUP` — không để mất lối vào. */
const UNGROUPED_CODE = '__UNGROUPED__';

/** Tab cấp 1 (nhóm) và các bước/loại chứng từ của nhóm đó (tab cấp 2). */
export interface DocGroupTab {
  code: string;
  label: string;
  steps: ProcessStepDoc[];
}

@Component({
  selector: 'app-document-list',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmInputText,
    CmmSelectComponent,
    CmmButtonComponent,
    CmmSearchInputComponent,
    CmmTabComponent,
    CmmTabListComponent,
    CmmTabsComponent,
    StatusBadgeDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    BulkActionBarComponent,
    RowActionsComponent,
    ProcessContextBarComponent,
  ],
  providers: [ProcessContextStore],
  templateUrl: './document-list.component.html',
  styleUrl: './document-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocumentListComponent implements OnInit {
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);
  private readonly documentDynamicService = inject(DocumentDynamicService);
  private readonly docTypeService = inject(DocTypeService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly cdr = inject(ChangeDetectorRef);
  private readonly destroyRef = inject(DestroyRef);
  private readonly listActions = inject(DocumentListActionsService);
  private readonly savedNotifier = inject(DocumentSavedNotifier);
  private readonly processMenuService = inject(ProcessMenuService);
  private readonly tokenService = inject(TokenService);
  /** Mốc của lần đổi route gần nhất — kết quả tra menu mặc định về muộn của route cũ bị bỏ. */
  private routeSeq = 0;
  /** Ngữ cảnh lá menu động (route `menu/:menuCode`). Vào từ nhóm "Biểu mẫu chứng từ" thì để trống. */
  readonly ctx = inject(ProcessContextStore);
  readonly menuCode = signal<string | null>(null);

  /** `stepKey` của tab đang chọn — khoá theo bước, không theo mã: BBLM, BBBGM có ở cả KTCL trước và sau nhập kho. */
  readonly activeTab = signal<string | null>(null);

  /**
   * Tính toán danh sách Tab:
   * Chỉ hiện các tab chứng từ khi có luồng BPMN thật sự được cấu hình (ctx.stepDocs).
   * Nếu chưa có cây quy trình cho tổ hợp đã chọn thì trả về mảng rỗng (không hiện tất cả phiếu ở giao diện ngoài).
   */
  readonly effectiveSteps = computed<ProcessStepDoc[]>(() => {
    const steps = this.ctx.stepDocs();
    if (steps?.length) {
      return steps;
    }
    return [];
  });

  /** Bước của tab đang chọn. */
  readonly activeStep = computed<ProcessStepDoc | null>(
    () => this.effectiveSteps().find((s) => s.stepKey === this.activeTab()) ?? null,
  );
  /** Mã loại chứng từ của tab đang chọn. */
  readonly activeDocCode = computed<string | null>(() => this.activeStep()?.docType ?? null);

  /** Danh mục nhóm chứng từ (`AP_DOMAIN TYPE=DOC_GROUP`), thứ tự tab = `VALUE`. */
  private readonly docGroupDomains = signal<ApDomain[]>([]);

  /**
   * Tab cấp 1: nhóm chứng từ có ít nhất một bước trong quy trình đang mở, theo thứ tự `VALUE`.
   * Bước mà loại chứng từ chưa gán nhóm (hoặc gán mã không có trong danh mục) vào nhóm "Khác" ở cuối.
   * Rỗng ⇒ chưa nạp được danh mục nhóm / chưa gán nhóm cho loại nào ⇒ template rơi về hàng tab phẳng cũ.
   */
  readonly groupTabs = computed<DocGroupTab[]>(() => {
    const steps = this.effectiveSteps();
    const domains = this.docGroupDomains();
    if (steps.length === 0 || domains.length === 0) {
      return [];
    }
    const groupOfDoc = new Map(this.docTypeList().map((d) => [d.code, d.docGroup ?? null]));
    const known = new Set(domains.map((d) => d.code));
    const buckets = new Map<string, ProcessStepDoc[]>();
    for (const step of steps) {
      const group = groupOfDoc.get(step.docType);
      const key = group && known.has(group) ? group : UNGROUPED_CODE;
      buckets.set(key, [...(buckets.get(key) ?? []), step]);
    }
    const tabs: DocGroupTab[] = [...domains]
      .sort((a, b) => (a.value ?? '').localeCompare(b.value ?? ''))
      .flatMap((d) => {
        const steps = buckets.get(d.code);
        return steps ? [{ code: d.code, label: this.groupLabel(d.name), steps }] : [];
      });
    const ungrouped = buckets.get(UNGROUPED_CODE);
    if (ungrouped) {
      tabs.push({ code: UNGROUPED_CODE, label: 'Khác', steps: ungrouped });
    }
    // Không có gì để gom (chưa loại nào gán nhóm) ⇒ dùng hàng tab phẳng cũ.
    return tabs.length === 1 && tabs[0].code === UNGROUPED_CODE ? [] : tabs;
  });

  /** Nhóm chứa tab chứng từ đang chọn — suy ra từ `activeTab`, không giữ state riêng để khỏi lệch. */
  readonly activeGroup = computed<DocGroupTab | null>(
    () => this.groupTabs().find((g) => g.steps.some((s) => s.stepKey === this.activeTab())) ?? null,
  );

  /** Tab cấp 2: loại chứng từ của nhóm đang chọn — hiện cả khi nhóm chỉ có một loại. */
  readonly subTabs = computed<ProcessStepDoc[]>(() => this.activeGroup()?.steps ?? []);

  /**
   * Nút Thêm mới. Nhập hàng ở chế độ Tra cứu chỉ có Xuất danh sách — chứng từ lập từ cây tiến trình, Quyết định lập ở
   * Quản lý văn bản (0-thiet-ke-tong-quan.md §4.2, lenh-nhap-kho.md:164, qd-nhap-hang.md "Không có nút Thêm mới").
   * Xuất hàng: ẩn ở tab Quyết định (§4.3), các loại chứng từ khác vẫn có. Nhóm lấy theo tab đang mở, chưa có nhóm thì theo
   * `docGroup` của loại chứng từ đang chọn.
   */
  readonly canCreate = computed(() => {
    const code = this.activeDocCode();
    const group = this.activeGroup()?.code ?? this.docTypeList().find((d) => d.code === code)?.docGroup;
    return canCreateInList(this.direction(), group);
  });

  /**
   * Người dùng đã tự bấm một tab chưa. Chưa bấm ⇒ màn giữ ở loại chứng từ đầu của nhóm đầu, kể cả khi
   * danh mục nhóm nạp xong SAU lần chọn tab đầu tiên; đã bấm thì không tự nhảy khỏi lựa chọn của họ.
   * Về `false` mỗi khi đổi ngữ cảnh (menu / Hình thức) — xem effect đầu của constructor.
   */
  private userPickedTab = false;

  /** Theo prototype: tiêu đề là tên menu (Nhập hàng / Xuất hàng); loại hàng + hình thức đã hiện ở 2 hàng chọn bên dưới. */
  readonly displayHeaderTitle = computed(
    () => this.ctx.menuItem()?.label || (this.direction() === 'import' ? 'Nhập hàng' : 'Xuất hàng'),
  );

  readonly activeTabTitle = computed(() => {
    const found = this.activeStep();
    if (found?.label) {
      const lbl = found.label.trim();
      if (lbl.toLowerCase().startsWith('danh sách')) {
        return lbl;
      }
      return `Danh sách ${lbl.charAt(0).toLowerCase() + lbl.slice(1)}`;
    }
    return `Danh sách quyết định ${this.direction() === 'import' ? 'nhập' : 'xuất'} hàng`;
  });

  constructor() {
    // Chiều theo MODULE_CODE của mục menu; đổi Loại hàng × Hình thức ⇒ lọc lại từ trang đầu.
    effect(() => {
      const item = this.ctx.menuItem();
      this.ctx.selectedMethod();
      const steps = this.effectiveSteps(); // Use effectiveSteps instead of ctx.stepDocs()

      if (!item) {
        return; // chưa nạp xong ngữ cảnh menu: gọi search lúc này sẽ không có bộ lọc quy trình
      }
      untracked(() => {
        const dir = this.ctx.direction();
        if (dir) {
          this.direction.set(dir.toLowerCase() as DocumentDirection);
        }

        this.userPickedTab = false;
        if (steps?.length) {
          if (!(this.activeTab() && steps.some((s) => s.stepKey === this.activeTab()))) {
            this.activeTab.set(this.defaultTab(steps));
          }
        } else {
          this.activeTab.set(null);
        }

        this.loadActiveDocType(this.activeDocCode());
        this.page.set(0);
        this.loadDocuments();
      });
    });

    // Danh mục nhóm / loại chứng từ nạp xong sau lần chọn tab đầu ⇒ đưa về loại đầu của nhóm đầu
    // (nếu người dùng chưa tự bấm). Chỉ nạp lại danh sách khi tab thực sự đổi.
    effect(() => {
      const first = this.groupTabs()[0]?.steps[0];
      if (!first) {
        return;
      }
      untracked(() => {
        if (this.userPickedTab || this.activeTab() === first.stepKey) {
          return;
        }
        this.activeTab.set(first.stepKey);
        this.loadActiveDocType(first.docType);
        this.page.set(0);
        this.loadDocuments();
      });
    });

    // Tiêu đề cột Tổng SL kèm đơn vị theo loại hàng (Kg / Chiếc) — dựng lại cột khi đổi Loại hàng ở thanh ngữ cảnh
    effect(() => {
      this.ctx.selectedGoods();
      if (this.direction() === 'export' && this.activeDocType()) {
        untracked(() => {
          this.buildColumns();
          this.cdr.markForCheck();
        });
      }
    });

    effect(() => {
      const isShowing = this.showCreateModal();
      const mainEl = document.querySelector('main');
      if (isShowing) {
        document.body.style.overflow = 'hidden';
        if (mainEl) {
          mainEl.style.overflow = 'hidden';
        }
      } else {
        document.body.style.overflow = '';
        if (mainEl) {
          mainEl.style.overflow = '';
        }
      }
    });

    this.destroyRef.onDestroy(() => {
      document.body.style.overflow = '';
      const mainEl = document.querySelector('main');
      if (mainEl) {
        mainEl.style.overflow = '';
      }
    });
  }

  @ViewChild('docNoTemplate', { static: true })
  docNoTemplate!: TemplateRef<unknown>;

  @ViewChild('statusTemplate', { static: true })
  statusTemplate!: TemplateRef<unknown>;

  @ViewChild('dateTemplate', { static: true })
  dateTemplate!: TemplateRef<unknown>;

  @ViewChild('actionTemplate', { static: true })
  actionTemplate!: TemplateRef<unknown>;

  /** Ô cột lấy theo cấu hình DOC_TYPE_LIST_COL (giá trị ở DOC_ATTR hoặc cột DOC_HEADER). */
  @ViewChild('attrTemplate', { static: true })
  attrTemplate!: TemplateRef<unknown>;

  /** Biểu mẫu của tab đang chọn (kèm `listCols`); `null` = không có tab ⇒ bộ cột mặc định. */
  readonly activeDocType = signal<DocType | null>(null);
  readonly fieldFilterDefinitions = computed(() => documentFilterDefinitions(this.activeDocType()));

  /** Các số ô tìm nhanh của thẻ đang mở tìm theo — rỗng thì BE tìm theo số chứng từ / công văn / hợp đồng. */
  readonly quickSearchFields = computed(() => quickSearchFieldNames(this.activeDocType()));
  readonly fieldFilterValues = signal<Record<string, DocumentFilterValue>>({});

  setFieldFilter(key: string, part: keyof DocumentFilterValue, value: string | null): void {
    this.fieldFilterValues.update((current) => ({ ...current, [key]: { ...current[key], [part]: value ?? '' } }));
  }

  readonly direction = signal<DocumentDirection>('import');
  readonly docTypeList = signal<DocType[]>([]);
  readonly documents = signal<DocHeaderDto[]>([]);

  /**
   * Dòng hiển thị: BE không trả `docTypeName` nên ghép tên từ `docTypeCode` bằng danh sách biểu mẫu đã tải;
   * chưa có tên thì hiện mã loại.
   */
  readonly rows = computed<DocHeaderDto[]>(() => {
    const nameByCode = new Map(this.docTypeList().map((docType) => [docType.code, docType.name]));
    return this.documents().map((doc) => ({
      ...doc,
      docTypeName: doc.docTypeName || (doc.docTypeCode ? (nameByCode.get(doc.docTypeCode) ?? doc.docTypeCode) : undefined),
    }));
  });

  /** Chứng từ xuất có ô chọn nhiều dòng để xóa (LXK, BKCH_X, BBGN_X, BBHD, BCKQ) — nhập hàng và loại khác không có. */
  readonly bulkEnabled = computed(() => canBulkDeleteInList(this.direction(), this.activeDocType()?.code));
  /** Dòng của bảng: chỉ bản Dự thảo tích chọn được (cờ `disabled` của `cdtnn-table`). */
  readonly tableRows = computed(() =>
    this.bulkEnabled() ? this.rows().map((r) => ({ ...r, disabled: !isBulkDeletableStatus(r.approvalStatus) })) : this.rows(),
  );
  /** Dòng đang tích chọn (chỉ Dự thảo) — thanh "Dòng đã chọn N" + nút Xóa. */
  readonly selectedRows = signal<DocHeaderDto[]>([]);
  readonly bulkActions: BulkAction[] = [
    { labelKey: 'common.delete', key: 'delete', icon: 'pi pi-trash', severity: 'danger', outlined: true },
  ];

  /**
   * Tab trạng thái (chỉ chứng từ xuất mở độc lập): tab đang chọn gắn với loại chứng từ đã chọn nó, đổi loại thì về Tất cả.
   * `statusCounts` = `null` khi chưa có / BE lỗi — tab hiện không kèm số.
   */
  readonly statusTabs = STATUS_TABS;
  readonly statusTabsShown = computed(() =>
    statusTabsEnabled(this.direction(), this.activeDocCode(), this.effectiveSteps().length > 0),
  );
  private readonly statusTabState = signal<{ docCode: string; tab: string }>({ docCode: '', tab: 'ALL' });
  readonly statusTab = computed(() => {
    const state = this.statusTabState();
    return state.docCode === (this.activeDocCode() ?? '') ? state.tab : 'ALL';
  });
  readonly statusCounts = signal<Record<string, number> | null>(null);
  private statusCountSub?: Subscription;

  readonly loading = signal<boolean>(false);
  /** Đang chờ BE dựng tệp "Xuất danh sách" — khóa nút để không bấm đúp. */
  readonly exporting = signal<boolean>(false);

  /** Tên biểu mẫu của tab đang chọn — dùng đặt tên tệp xuất; không có tab thì null. */
  readonly activeStepLabel = computed(() => this.activeStep()?.label ?? null);
  readonly totalElements = signal<number>(0);
  readonly page = signal<number>(0);
  readonly pageSize = signal<number>(10);
  readonly advancedFilterVisible = signal<boolean>(false);

  readonly showCreateModal = signal<boolean>(false);
  readonly selectedCreateDocCode = signal<string>('');

  /** Cấu hình phân trang chuẩn hệ thống DTNN */
  /** Số dòng / trang: Quyết định xuất hàng 5/10/20/50 (md §4.1), còn lại bộ chung. */
  readonly pageSizeOptions = computed(() => pageSizeOptionsFor(this.direction(), this.activeDocType()?.docGroup));
  readonly statusOptions = DOCUMENT_APPROVAL_STATUS_OPTIONS;
  readonly executionStatusOptions = Object.entries(DOCUMENT_EXECUTION_STATUS_LABELS).map(([value, label]) => ({ value, label }));
  readonly yearOptions = [
    { label: 'Tất cả các năm', value: '' },
    ...Array.from(new Set([
      ...DOCUMENT_YEAR_OPTIONS.map((o) => Number(o.value)).filter(Boolean),
      ...Array.from({ length: 12 }, (_, i) => new Date().getFullYear() + 1 - i),
    ])).sort((a, b) => b - a).map((year) => ({ label: String(year), value: String(year) })),
  ];

  readonly quickForm = this.fb.group({
    keyword: [''],
  });

  readonly filterForm = this.fb.group({
    docTypeCode: [''],
    docNo: [''],
    planYear: [''],
    approvalStatus: [''],
  });

  columns: ColumnDefinition[][] = [];

  /** Có cây bước quy trình ⇒ chỉ biểu mẫu thuộc quy trình đó; không có ⇒ mọi biểu mẫu. */
  private readonly scopedDocTypes = computed(() => {
    const steps = this.ctx.stepDocs();
    if (!steps) {
      return this.docTypeList();
    }
    const codes = new Set(steps.map((s) => s.docType));
    return this.docTypeList().filter((d) => codes.has(d.code));
  });

  readonly docTypeOptions = computed(() => [
    { label: 'Tất cả biểu mẫu', value: '' },
    ...this.scopedDocTypes().map((d) => ({
      label: `${d.name} (${d.code})`,
      value: d.code,
    })),
  ]);

  readonly createDocTypeOptions = computed(() =>
    this.docTypeList().map((d) => ({
      label: `${d.name} (${d.code})`,
      value: d.code,
    })),
  );

  ngOnInit(): void {
    this.buildColumns();
    this.loadDocGroups();
    // Nơi khác (cây tiến trình, tab khác) vừa lưu / xóa chứng từ cùng loại ⇒ danh sách đang mở tự nạp lại
    this.savedNotifier.saved$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((code) => this.reloadOnSaved(code));

    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const seq = ++this.routeSeq;
      const menuCode = params.get('menuCode');
      const dirParam = (params.get('direction') || 'import').toLowerCase() as DocumentDirection;
      this.direction.set(dirParam === 'export' ? 'export' : 'import');

      if (menuCode) {
        this.openMenu(menuCode);
        return;
      }
      // Route cũ `/document-dynamic/{import|export}` không mang mã menu: lấy mục quy trình mặc định của chiều từ cây menu.
      this.processMenuService
        .defaultMenuCode(this.direction() === 'export' ? 'EXPORT' : 'IMPORT')
        .pipe(takeUntilDestroyed(this.destroyRef))
        .subscribe((code) => {
          if (seq !== this.routeSeq) {
            return;
          }
          if (code) {
            this.openMenu(code);
          } else {
            this.ctx.warning.set('Chưa có mục menu quy trình nào thuộc chiều này (Quản lý menu + Danh mục dùng chung MODULE_CODE).');
          }
        });
    });
  }

  private openMenu(menuCode: string): void {
    this.menuCode.set(menuCode);
    this.loadDocTypes();
    const q = this.route.snapshot.queryParamMap;
    this.ctx.init(menuCode, { goods: q.get('goods'), method: q.get('method') });
  }

  /**
   * Biểu mẫu có cấu hình cột danh sách (DOC_TYPE_LIST_COL) ⇒ dựng cột theo cấu hình, rồi thêm Trạng thái + Thao tác;
   * chưa cấu hình ⇒ bộ cột mặc định. Chứng từ không trình ký (vd Quyết định) đổi cột trạng thái sang Trạng thái thực hiện.
   */
  private buildColumns(): void {
    const docType = this.activeDocType();
    const configured = defaultListColumns(docType).filter((c) => !isStatusListCol(c.fieldKey));
    const listCols = configured.filter((c) => !isProcessedAtListCol(c.fieldKey));
    // Ngày xử lý: sau cột Trạng thái, chỉ danh sách nhập hàng (quy-uoc-ql-nk.md)
    const afterStatus = this.direction() === 'import' ? configured.filter((c) => isProcessedAtListCol(c.fieldKey)) : [];
    if (!docType || !(docType.listCols ?? []).some((column) => column.status !== 0)) {
      this.columns = DOCUMENT_LIST_COLUMNS(this.docNoTemplate, this.statusTemplate, this.dateTemplate, this.actionTemplate);
      return;
    }
    const labelByKey = new Map((docType.fields ?? []).map((f) => [f.fieldKey, f.label]));
    const direction = this.direction();
    const goods = this.ctx.selectedGoods();
    const cols: ColumnDefinition[] = listCols.map((c: DocTypeListCol, i) => ({
      header: listColumnHeader(direction, docType.code, c.fieldKey, c.label || labelByKey.get(c.fieldKey) || c.fieldKey, goods),
      field: c.fieldKey,
      ...(c.widthPx ? { width: `${c.widthPx}px` } : {}),
      customTemplate: c.fieldKey === 'DOC_NO' ? this.docNoTemplate : this.attrTemplate,
      index: i + 1,
    }));
    const statusHeader = docType.requireApproval === 0 ? 'Trạng thái thực hiện' : 'Trạng thái';
    const [statusCol, actionCol] = DOCUMENT_LIST_TAIL_COLUMNS(this.statusTemplate, this.actionTemplate, statusHeader, cols.length + 1);
    const processed: ColumnDefinition[] = afterStatus.map((c, i) => ({
      header: c.label || labelByKey.get(c.fieldKey) || c.fieldKey,
      field: c.fieldKey,
      width: c.widthPx ? `${c.widthPx}px` : '130px',
      tdClassName: 'text-center',
      thClassName: 'text-center',
      customTemplate: this.attrTemplate,
      index: cols.length + 2 + i,
    }));
    this.columns = [[...cols, statusCol, ...processed, { ...actionCol, index: cols.length + 2 + processed.length }]];
  }

  /** Nạp cấu hình biểu mẫu của tab (kèm `listCols`) rồi dựng lại cột; luôn lấy mới để cấu hình cột vừa sửa có hiệu lực. */
  private loadActiveDocType(code: string | null): void {
    if (this.activeDocType()?.code !== code) {
      this.fieldFilterValues.set({});
    }
    if (!code) {
      this.activeDocType.set(null);
      this.buildColumns();
      return;
    }
    if (this.activeDocType()?.code === code) {
      return;
    }
    this.docTypeService.getDocTypeByCode(code, null, true).subscribe({
      next: (docType) => {
        if (this.activeDocCode() !== code) {
          return;
        }
        this.activeDocType.set(docType);
        this.buildColumns();
        this.cdr.markForCheck();
      },
      error: () => {
        this.activeDocType.set(null);
        this.buildColumns();
        this.cdr.markForCheck();
      },
    });
  }

  /** Nạp danh mục nhóm chứng từ; lỗi/chưa có ⇒ rỗng ⇒ màn dùng hàng tab phẳng như trước. */
  private loadDocGroups(): void {
    this.apDomainService
      .getByTypeActive(DOC_GROUP_DOMAIN_TYPE)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (groups) => {
          this.docGroupDomains.set(groups ?? []);
          this.cdr.markForCheck();
        },
        error: () => {
          this.docGroupDomains.set([]);
          this.cdr.markForCheck();
        },
      });
  }

  loadDocTypes(): void {
    // forceRefresh: danh sách "tree" được cache trong sessionStorage — bản cache cũ chưa có `docGroup`
    // thì mọi loại rơi vào nhóm "Khác".
    this.documentDynamicService.getTreeDocTypes(true).subscribe({
      next: (types: DocType[]) => {
        this.docTypeList.set(types);
        if (types.length > 0 && !this.selectedCreateDocCode()) {
          this.selectedCreateDocCode.set(types[0].code);
        }
        this.cdr.markForCheck();
      },
      error: () => {
        this.docTypeList.set([]);
        this.cdr.markForCheck();
      },
    });
  }

  private searchSub?: Subscription;

  loadDocuments(): void {
    // Nạp lại danh sách thì bỏ lựa chọn cũ (đổi trang / bộ lọc / tab không giữ dòng đã tích)
    this.selectedRows.set([]);
    // Bỏ request cũ để kết quả về muộn không đè lên kết quả của bộ lọc mới.
    this.searchSub?.unsubscribe();

    // Nếu đã chọn Loại hàng mà chưa có/chưa chọn Hình thức, hoặc tổ hợp chưa có quy trình/bước chứng từ nào:
    // không tải tất cả chứng từ của các loại hàng/quy trình khác ra ngoài (áp dụng cho cả Nhập và Xuất).
    const hasGoods = !!this.ctx.selectedGoods();
    const hasMethod = !!this.ctx.selectedMethod();
    const hasSteps = !!(this.effectiveSteps() && this.effectiveSteps().length > 0);

    if (hasGoods && !(hasMethod && hasSteps)) {
      this.documents.set([]);
      this.totalElements.set(0);
      this.loading.set(false);
      this.cdr.markForCheck();
      return;
    }

    this.loading.set(true);
    this.cdr.markForCheck();

    this.refreshStatusCounts();
    this.searchSub = this.documentDynamicService.searchDocuments(this.buildSearchParams()).subscribe({
      next: (res: DocHeaderPageResponse) => {
        this.documents.set(res.content || []);
        this.totalElements.set(res.totalElements || 0);
        this.loading.set(false);
        this.cdr.markForCheck();
      },
      error: () => {
        this.documents.set([]);
        this.totalElements.set(0);
        this.loading.set(false);
        this.cdr.markForCheck();
      },
    });
  }

  /** Điều kiện lọc đang áp dụng (tab, tìm nhanh, lọc nâng cao, ngữ cảnh menu) — danh sách và "Xuất danh sách" dùng chung. */
  private buildSearchParams(): DocHeaderSearchParams {
    const quickKeyword = (this.quickForm.controls.keyword.value || '').trim();
    const filterVal = this.filterForm.value;
    const configuredFilters = this.fieldFilterDefinitions();
    const useConfiguredFilters = configuredFilters.length > 0;
    return {
      direction: this.direction() === 'import' ? 'IMPORT' : 'EXPORT',
      keyword: quickKeyword || undefined,
      docNo: useConfiguredFilters ? undefined : filterVal.docNo?.trim() || undefined,
      docTypeCode: this.activeDocCode() || filterVal.docTypeCode || undefined,
      inspectionKind: this.activeStep()?.inspectionKind,
      planYear: !useConfiguredFilters && filterVal.planYear ? Number(filterVal.planYear) : undefined,
      approvalStatus: this.statusTabFilter() ?? (useConfiguredFilters ? undefined : filterVal.approvalStatus || undefined),
      fieldFilters: documentFieldFilters(configuredFilters, this.fieldFilterValues()),
      // Xuất hàng: cột ô chọn (Chi cục · Điểm kho · Kho · Ngăn/Lô…) hiện tên thay vì ID — chiều nhập giữ cách hiện cũ
      withLabels: this.direction() === 'export' || undefined,
      method: this.ctx.selectedMethod() || undefined,
      processKey: this.ctx.selectedProc()?.processKey || undefined,
      // BE nhận trang 1-based (tự trừ 1).
      page: this.page() + 1,
      pageSize: this.pageSize(),
      // Mới tạo nhất lên đầu (docHeaderId làm khoá phụ ở service để các bản ghi cùng giây không đổi chỗ giữa các trang)
      sortField: 'createdAt',
      sortDirection: 'DESC',
    };
  }

  /** Trạng thái duyệt của tab đang chọn; `null` khi không có dải tab hoặc đang ở Tất cả. */
  private statusTabFilter(): string | null {
    const tab = this.statusTab();
    return this.statusTabsShown() && tab !== 'ALL' ? tab : null;
  }

  onStatusTabChange(value: TabChangeValue): void {
    if (typeof value !== 'string') {
      return;
    }
    this.statusTabState.set({ docCode: this.activeDocCode() ?? '', tab: value });
    this.page.set(0);
    this.loadDocuments();
  }

  /** Số đếm của tab: cùng điều kiện lọc với danh sách nhưng không kèm trạng thái — nạp lại mỗi lần danh sách nạp lại. */
  private refreshStatusCounts(): void {
    this.statusCountSub?.unsubscribe();
    if (!this.statusTabsShown()) {
      this.statusCounts.set(null);
      return;
    }
    this.statusCountSub = this.documentDynamicService
      .countByStatus({ ...this.buildSearchParams(), approvalStatus: undefined })
      .subscribe((counts) => {
        this.statusCounts.set(counts);
        this.cdr.markForCheck();
      });
  }

  handleSearch(): void {
    this.page.set(0);
    this.loadDocuments();
  }

  handleReset(): void {
    this.fieldFilterValues.set({});
    this.statusTabState.set({ docCode: this.activeDocCode() ?? '', tab: 'ALL' });
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      docTypeCode: '',
      docNo: '',
      planYear: '',
      approvalStatus: '',
    });
    this.page.set(0);
    this.loadDocuments();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((val) => !val);
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.page.set(event.page ?? 0);
    this.pageSize.set(event.rows ?? 10);
    this.loadDocuments();
  }

  /** Bấm tab nhóm ⇒ vào loại chứng từ đầu tiên của nhóm; các loại còn lại hiện ở tab con. */
  selectGroup(group: DocGroupTab): void {
    if (this.activeGroup()?.code === group.code || group.steps.length === 0) {
      return;
    }
    this.selectTab(group.steps[0].stepKey);
  }

  /** `cmm-tabs` phát giá trị tab (mã nhóm) ⇒ tìm nhóm rồi chọn như bấm tab cũ. */
  onGroupTabChange(code: TabChangeValue): void {
    const group = this.groupTabs().find((g) => g.code === String(code));
    if (group) {
      this.selectGroup(group);
    }
  }

  onStepTabChange(stepKey: TabChangeValue): void {
    if (stepKey !== undefined) {
      this.selectTab(String(stepKey));
    }
  }

  /** `NAME` của nhóm viết trung tính "nhập/xuất" — thay bằng chiều của menu đang mở (xem database-design.md §DOC_TYPE). */
  private groupLabel(name: string): string {
    const word = this.direction() === 'import' ? 'nhập' : 'xuất';
    return name.replace(/nhập\s*\/\s*xuất/gi, (m) => (m.startsWith(m[0].toUpperCase()) ? word[0].toUpperCase() + word.slice(1) : word));
  }

  /** Bước mặc định khi vào màn: đầu của nhóm đầu; chưa có nhóm thì bước đầu của quy trình. */
  private defaultTab(steps: ProcessStepDoc[]): string {
    return this.groupTabs()[0]?.steps[0]?.stepKey ?? steps[0].stepKey;
  }

  selectTab(stepKey: string): void {
    this.userPickedTab = true;
    if (this.activeTab() === stepKey) {
      return;
    }
    this.activeTab.set(stepKey);
    this.loadActiveDocType(this.activeDocCode());
    this.page.set(0);
    this.loadDocuments();
  }

  openCreateModal(): void {
    const activeCode = this.activeDocCode();
    if (activeCode) {
      this.selectedCreateDocCode.set(activeCode);
      this.confirmCreate();
      return;
    }

    if (this.docTypeList().length > 0 && !this.selectedCreateDocCode()) {
      this.selectedCreateDocCode.set(this.docTypeList()[0].code);
    }
    this.showCreateModal.set(true);
  }

  confirmCreate(): void {
    const code = this.selectedCreateDocCode();
    if (!code) {
      return;
    }
    this.showCreateModal.set(false);
    this.router.navigate([...this.basePath(), 'create'], {
      queryParams: { docCode: code, ...this.contextQuery() },
    });
  }

  viewDetail(item: DocHeaderDto): void {
    if (!item.docHeaderId) {
      return;
    }
    this.router.navigate([...this.basePath(), item.docHeaderId], {
      queryParams: { docCode: item.docTypeCode, mode: 'view', ...this.contextQuery() },
    });
  }

  editDetail(item: DocHeaderDto): void {
    if (!item.docHeaderId) {
      return;
    }
    this.router.navigate([...this.basePath(), item.docHeaderId], {
      queryParams: { docCode: item.docTypeCode, mode: 'edit', ...this.contextQuery() },
    });
  }

  handleSelectionChange(rows: DocHeaderDto[] | null | undefined): void {
    this.selectedRows.set((rows ?? []).filter((r) => isBulkDeletableStatus(r.approvalStatus)));
  }

  handleClearSelection(): void {
    this.selectedRows.set([]);
  }

  handleBulkAction(key: string): void {
    if (key !== 'delete') {
      return;
    }
    this.listActions
      .deleteMany(this.selectedRows())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe(() => {
        this.selectedRows.set([]);
        this.loadDocuments();
      });
  }

  deleteDocument(item: DocHeaderDto): void {
    this.listActions
      .delete(item)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((changed) => this.reloadIf(changed));
  }

  /** Thao tác trong menu ⋮ của dòng (Gửi duyệt, Phê duyệt, Từ chối, Hủy, Nhân bản, Tải file). */
  onRowAction(action: string, item: DocHeaderDto): void {
    if (action === 'clone') {
      if (item.docHeaderId && item.docTypeCode) {
        this.router.navigate([...this.basePath(), 'create'], {
          queryParams: { docCode: item.docTypeCode, cloneFrom: item.docHeaderId, ...this.contextQuery() },
        });
      }
      return;
    }
    this.listActions
      .run(action as DocumentRowAction, item)
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((changed) => this.reloadIf(changed));
  }

  /** Nút của cột Thao tác theo trạng thái duyệt của dòng + loại chứng từ đang mở có trình ký không. */
  rowActionsOf(row: DocHeaderDto): DocumentRowActionSet {
    return getRowActionSet(
      row.approvalStatus,
      row.canSign,
      this.activeDocType()?.requireApproval !== 0,
      row.allowCancelWhilePending === true,
      row.readOnlyRecord === true,
      this.direction() !== 'export' && row.cloneLocked !== true,
      row.cancelLocked === true ||
        cancelReservedForOther(row.cancelUser, currentUsername(this.tokenService?.getAccessToken())),
    );
  }

  /** `code = null` (xóa, không biết loại) hoặc trùng loại đang xem ⇒ nạp lại, giữ trang hiện tại. */
  private reloadOnSaved(code: string | null): void {
    const active = this.activeDocCode();
    if (code === null || !active || code === active) {
      this.loadDocuments();
    }
  }

  private reloadIf(changed: boolean): void {
    if (changed) {
      this.loadDocuments();
    }
  }

  /** Gốc route màn form: lá menu động đi `menu/{MENU_CODE}`, nhóm "Biểu mẫu chứng từ" đi `{direction}`. */
  private basePath(): (string | number)[] {
    const menuCode = this.menuCode();
    return menuCode ? ['/document-dynamic/menu', menuCode] : ['/document-dynamic', this.direction()];
  }

  /** Lựa chọn Loại hàng × Hình thức mang sang màn form, để màn đó mở đúng tổ hợp đang xem. */
  private contextQuery(): Record<string, string> {
    if (!this.menuCode()) {
      return {};
    }
    const goods = this.ctx.selectedGoods();
    const method = this.ctx.selectedMethod();
    // Tab thuộc nhóm KTCL trước / sau nhập kho: màn lập mới điền sẵn + khoá Loại kiểm tra theo tab
    const inspectionKind = this.activeStep()?.inspectionKind;
    return { ...(goods ? { goods } : {}), ...(method ? { method } : {}), ...(inspectionKind ? { inspectionKind } : {}) };
  }

  /** "Xuất danh sách" theo ĐÚNG điều kiện đang lọc — BE dựng tệp Excel cho toàn bộ danh sách, không chỉ trang hiện tại. */
  handleExport(): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.listActions
      .exportList(this.buildSearchParams(), this.activeStepLabel())
      .pipe(
        finalize(() => this.exporting.set(false)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe();
  }

  /**
   * Nút « ở danh sách về trang chủ (quy-tac-chung.md: danh sách → về menu phân hệ). KHÔNG dùng `location.back()`:
   * từ chi tiết bấm « sang danh sách rồi bấm « nữa sẽ lùi lịch sử về lại đúng chứng từ vừa rời.
   */
  goBack(): void {
    this.router.navigate(['/']);
  }

  formatDateDisplay(val?: string | null): string {
    if (!val) {
      return '—';
    }
    return formatDate(val, false) || val;
  }

  getApprovalBadge(status?: string | null): StatusType {
    switch (status) {
      case DOCUMENT_APPROVAL_STATUS.approved:
        return 'active';
      case DOCUMENT_APPROVAL_STATUS.pending:
        return 'blue';
      case DOCUMENT_APPROVAL_STATUS.rejected:
      case DOCUMENT_APPROVAL_STATUS.cancelled:
        return 'danger';
      default:
        return 'disabled';
    }
  }

  getApprovalLabel(status?: string | null): string {
    switch (status) {
      case DOCUMENT_APPROVAL_STATUS.approved:
        return 'Đã duyệt';
      case DOCUMENT_APPROVAL_STATUS.pending:
        return 'Chờ duyệt';
      case DOCUMENT_APPROVAL_STATUS.rejected:
        return 'Từ chối';
      case DOCUMENT_APPROVAL_STATUS.cancelled:
        return 'Đã hủy';
      case DOCUMENT_APPROVAL_STATUS.draft:
        return 'Dự thảo';
      default:
        return status || '—';
    }
  }

  /**
   * Sửa trên dòng: luật duyệt (document-list-row-actions.ts) + (nếu theo dõi) Trạng thái thực hiện = Chưa thực hiện —
   * cùng luật màn chi tiết. Bản Từ chối không sửa trên dòng (số đông tài liệu: chỉ Xem); loại được sửa
   * (DocTypePolicyService) thì mở Xem rồi bấm Chỉnh sửa — danh sách không có cờ theo loại.
   */
  canEditRow(row: DocHeaderDto, actions: DocumentRowActionSet): boolean {
    if (row.readOnlyRecord) {
      return false;
    }
    const execution = row.executionStatus;
    if (execution && execution !== DOCUMENT_EXECUTION_STATUS.notStarted) {
      return false;
    }
    if (row.approvalStatus === DOCUMENT_APPROVAL_STATUS.rejected) {
      return false;
    }
    if (this.isImportDecision(row)) {
      return isImportDecisionApprovalOpen(row.approvalStatus);
    }
    return actions.showEdit;
  }

  /** Xóa trên dòng: Quyết định chiều nhập theo luật riêng (BE còn chặn khi có chứng từ con), loại khác theo trạng thái duyệt. */
  canDeleteRow(row: DocHeaderDto, actions: DocumentRowActionSet): boolean {
    if (row.readOnlyRecord) {
      return false;
    }
    return this.isImportDecision(row) ? isImportDecisionApprovalOpen(row.approvalStatus) : actions.showDelete;
  }

  private isImportDecision(row: DocHeaderDto): boolean {
    return this.direction() === 'import' && !!row.executionStatus;
  }

  /** Cột trạng thái: chứng từ có Trạng thái thực hiện thì hiện trạng thái đó, không thì trạng thái duyệt. */
  statusBadge(row: DocHeaderDto): StatusType {
    switch (row.executionStatus) {
      case DOCUMENT_EXECUTION_STATUS.completed:
        return 'active';
      case DOCUMENT_EXECUTION_STATUS.inProgress:
        return 'blue';
      case DOCUMENT_EXECUTION_STATUS.notStarted:
        return 'disabled';
      default:
        return this.getApprovalBadge(row.approvalStatus);
    }
  }

  statusText(row: DocHeaderDto): string {
    return row.executionStatus
      ? (DOCUMENT_EXECUTION_STATUS_LABELS[row.executionStatus] ?? row.executionStatus)
      : this.getApprovalLabel(row.approvalStatus);
  }

  /** Chữ hiện trên ô + có bị cắt không (Trích yếu của Quyết định xuất: 30 ký tự kèm "…", tooltip hiện đủ). */
  listCellView(row: DocHeaderDto, fieldKey: string): { text: string; full: string; truncated: boolean } {
    const full = this.listCellDisplay(row, fieldKey);
    const docType = this.activeDocType();
    const max = cellMaxCharsFor(this.direction(), docType?.docGroup, fieldKey, docType?.code);
    const cut = truncateCell(full, max);
    return { text: cut.text, full, truncated: cut.truncated };
  }

  /**
   * Giá trị ô theo khoá trường: tên BE tra sẵn cho cột ô chọn (`attrLabels`, danh sách xuất hàng) trước, rồi DOC_ATTR (form động
   * ghi mọi khoá vào đó), rồi cột DOC_HEADER cùng tên.
   */
  listCellDisplay(row: DocHeaderDto, fieldKey: string): string {
    const camel = fieldKey.toLowerCase().replaceAll(/_([a-z])/g, (_, c: string) => c.toUpperCase());
    let raw: unknown = row.attrLabels?.[fieldKey] ?? row.attrs?.[fieldKey] ?? (row as Record<string, unknown>)[camel];
    if (raw === null || raw === undefined || raw === '') {
      const fallback = listCellFallbackKey(this.activeDocType()?.code, fieldKey);
      raw = fallback ? (row.attrs?.[fallback] ?? undefined) : undefined;
    }
    if (raw === null || raw === undefined || raw === '') {
      return '—';
    }
    let text: string;
    if (typeof raw === 'string') {
      text = raw;
    } else if (typeof raw === 'number' || typeof raw === 'boolean') {
      text = String(raw);
    } else {
      text = JSON.stringify(raw) ?? '';
    }
    if (this.isGroupedNumberField(fieldKey) && isPlainNumberText(text)) {
      return formatNumber(text) || text;
    }
    const dateTime = formatDateTimeDisplay(text);
    if (dateTime) {
      return dateTime;
    }
    return /^\d{4}-\d{2}-\d{2}/.test(text) ? this.formatDateDisplay(text) : text;
  }

  /** Cột số đại lượng (khối lượng, tiền…) ⇒ `1.234.567`; năm, mã/ID giữ nguyên. */
  private isGroupedNumberField(fieldKey: string): boolean {
    const field = this.activeDocType()?.fields?.find((f) => f.fieldKey === fieldKey);
    const isNumber =
      String(field?.dataType ?? '').toUpperCase() === 'NUMBER' || String(field?.widget ?? '').toUpperCase() === 'NUMBER';
    return isNumber && isGroupedNumberKey(fieldKey);
  }
}
