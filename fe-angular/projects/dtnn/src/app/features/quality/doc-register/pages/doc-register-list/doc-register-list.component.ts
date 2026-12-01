import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  type OnInit,
  type TemplateRef,
  ViewChild,
  computed,
  inject,
  signal,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  type CDTNNPaginatorState,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type ColumnDefinition,
  StatusBadgeDirective,
} from '@cdtnn-core/ui';
import { type RowActionMenuItem, RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { debounceTime } from 'rxjs';
import { QUALITY_PAGE_SIZE_OPTIONS, QUALITY_STATUS } from '../../../shared/constants/quality-common.const';
import { DOC_REGISTER_EMPTY } from '../../constants/doc-register.const';
import { DocRegisterTreeComponent } from '../../components/doc-register-tree/doc-register-tree.component';
import { DocRegisterFacade } from '../../doc-register.facade';
import type { DocRegisterRecord, DocRegisterSearchCriteria } from '../../dto/doc-register.dto';
import {
  formatDateRange,
  isDocRegisterEditable,
  mapDocRegisterOptions,
  mapDocRegisterTextOptions,
} from '../../utils/doc-register.util';
import { DOC_REGISTER_LIST_COLUMNS } from './doc-register-list.const';

/** Ô tìm nhanh lọc realtime: chờ ngừng gõ chừng này rồi mới gọi API (md dòng 20). */
const QUICK_SEARCH_DEBOUNCE_MS = 300;

/**
 * Màn **Quản lý chứng thư** — danh mục chứng từ chất lượng của hàng DTQG (md `6-Quan-ly-chung-thu.md`).
 *
 * Bố cục theo prototype `Tra-cuu-chung-tu`: Cây Loại hàng / Tên hàng ở cột trái; cột phải gồm HAI khung riêng (dạng
 * boxed) — khung tìm kiếm (ô tìm nhanh realtime + Lọc nâng cao 8 điều kiện) và khung danh sách (Nhập từ file / Xuất
 * danh sách / Thêm mới + lưới phân trang). Thêm/Sửa/Xem là popup, xóa là xóa mềm (Hiệu lực → Hết hiệu lực).
 *
 * Ba nguồn điều kiện ghép AND: ô tìm nhanh, Lọc nâng cao và nút cây. Component dựng điều kiện từ HAI FORM (tìm nhanh +
 * lọc nâng cao) mỗi khi tìm; nút cây do facade giữ và tự ghép thêm.
 *
 * Màn này THAY màn "Tra cứu chứng từ" cũ (dùng nhầm API `DOCUMENT`); route `tra-cuu-chung-tu` giữ nguyên.
 */
@Component({
  selector: 'dtnn-doc-register-list',
  standalone: true,
  imports: [
    ReactiveFormsModule,
    TranslatePipe,
    CmmSearchInputComponent,
    CmmSelectComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    StatusBadgeDirective,
    RowActionsComponent,
    DocRegisterTreeComponent,
  ],
  templateUrl: './doc-register-list.component.html',
  styleUrl: './doc-register-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DocRegisterListComponent implements OnInit {
  readonly facade = inject(DocRegisterFacade);
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);

  @ViewChild('textColTemplate', { static: true }) textColTemplate!: TemplateRef<unknown>;
  @ViewChild('docTypeColTemplate', { static: true }) docTypeColTemplate!: TemplateRef<unknown>;
  @ViewChild('docNoColTemplate', { static: true }) docNoColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTimeColTemplate', { static: true }) dateTimeColTemplate!: TemplateRef<unknown>;
  @ViewChild('physPeriodColTemplate', { static: true }) physPeriodColTemplate!: TemplateRef<unknown>;
  @ViewChild('foodSafetyPeriodColTemplate', { static: true }) foodSafetyPeriodColTemplate!: TemplateRef<unknown>;
  @ViewChild('attachmentsColTemplate', { static: true }) attachmentsColTemplate!: TemplateRef<unknown>;
  @ViewChild('statusColTemplate', { static: true }) statusColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = QUALITY_PAGE_SIZE_OPTIONS;
  readonly activeStatus = QUALITY_STATUS.ACTIVE;
  readonly emptyText = DOC_REGISTER_EMPTY;
  /** Cột Thao tác chỉ có Xem · Sửa · Xóa — mảng hằng để `cdtnn-row-actions` không vẽ lại mỗi lần kiểm tra thay đổi. */
  readonly noMenuItems: RowActionMenuItem[] = [];

  readonly advancedFilterVisible = signal(false);

  columns: ColumnDefinition[][] = [];

  readonly quickForm = this.fb.group({ keyword: [''] });

  /** 8 điều kiện của Lọc nâng cao (md dòng 22-31); Ngày cấp gồm hai ô Từ ngày / Đến ngày. */
  readonly filterForm = this.fb.group({
    warehouseId: [null as number | null],
    supplierId: [null as number | null],
    inspectionOrg: [null as string | null],
    goodsCategoryId: [null as number | null],
    goodsId: [null as number | null],
    contractNo: [null as string | null],
    bidPackage: [null as string | null],
    docDateFrom: [null as Date | null],
    docDateTo: [null as Date | null],
  });

  // Nguồn combobox của Lọc nâng cao — cùng nguồn `GET /doc-register/options` với popup Thêm/Sửa.
  readonly warehouseOptions = computed(() => mapDocRegisterOptions(this.facade.options()?.warehouses, (o) => o.id));
  readonly supplierOptions = computed(() => mapDocRegisterOptions(this.facade.options()?.suppliers, (o) => o.id));
  /** Giá trị là TÊN (backend lưu tên tổ chức). */
  readonly inspectionOrgOptions = computed(() =>
    mapDocRegisterOptions(this.facade.options()?.inspectionOrgs, (o) => o.name),
  );
  readonly goodsCategoryOptions = computed(() =>
    mapDocRegisterOptions(this.facade.options()?.goodsCategories, (o) => o.id),
  );
  /** TOÀN BỘ tên hàng — ô lọc KHÔNG cascade theo Loại hàng (md dòng 27). */
  readonly goodsOptions = computed(() => mapDocRegisterOptions(this.facade.options()?.goods, (o) => o.id));
  readonly contractOptions = computed(() => mapDocRegisterOptions(this.facade.options()?.contracts, (o) => o.code));
  readonly bidPackageOptions = computed(() => mapDocRegisterTextOptions(this.facade.options()?.bidPackages));

  /** Khóa của điều kiện lần tìm gần nhất — để lần tìm tự động (gõ) bỏ qua khi điều kiện không đổi. */
  private lastSearchKey = '';

  constructor() {
    this.destroyRef.onDestroy(() => this.facade.destroy());
    // Ô tìm nhanh lọc realtime, kể cả khi bấm × (xóa từ khóa phát valueChanges): ngừng gõ rồi mới gọi API.
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(QUICK_SEARCH_DEBOUNCE_MS), takeUntilDestroyed())
      .subscribe(() => this.runSearch(true));
  }

  ngOnInit(): void {
    this.columns = DOC_REGISTER_LIST_COLUMNS({
      text: this.textColTemplate,
      docType: this.docTypeColTemplate,
      docNoLink: this.docNoColTemplate,
      date: this.dateColTemplate,
      dateTime: this.dateTimeColTemplate,
      physPeriod: this.physPeriodColTemplate,
      foodSafetyPeriod: this.foodSafetyPeriodColTemplate,
      attachments: this.attachmentsColTemplate,
      status: this.statusColTemplate,
      action: this.actionColTemplate,
    });
    this.lastSearchKey = JSON.stringify(this.buildCriteria());
    this.facade.init();
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  /** Nút Tìm kiếm / Enter / kính lúp — luôn gọi lại, kể cả khi điều kiện không đổi (người dùng muốn làm tươi). */
  handleSearch(): void {
    this.runSearch();
  }

  /**
   * Nút Làm mới (icon xoay) trong Lọc nâng cao: xóa các điều kiện của bảng lọc nâng cao. Ô tìm nhanh và nút cây nằm
   * NGOÀI bảng nên giữ nguyên — đúng prototype (`btnAdvRefresh`: "CHỈ xóa các trường trong bộ lọc nâng cao").
   */
  handleReset(): void {
    this.filterForm.reset();
    this.runSearch();
  }

  handleSort(event: { field?: string; order?: number }): void {
    this.facade.changeSort(event);
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    this.facade.openFormDialog('add');
  }

  handleView(row: DocRegisterRecord): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: DocRegisterRecord): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: DocRegisterRecord): void {
    this.facade.confirmDelete(row);
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }

  handleExport(): void {
    this.facade.exportList();
  }

  /** Bản ghi Hết hiệu lực chỉ còn nút Xem (md dòng 59). */
  isEditable(row: DocRegisterRecord): boolean {
    return isDocRegisterEditable(row);
  }

  displayText(value?: string | null): string {
    return (value ?? '').trim() || DOC_REGISTER_EMPTY;
  }

  displayDate(value?: string | null): string {
    return formatDate(value, false) || DOC_REGISTER_EMPTY;
  }

  displayDateTime(value?: string | null): string {
    return formatDate(value, true) || DOC_REGISTER_EMPTY;
  }

  displayRange(from?: string | null, to?: string | null): string {
    return formatDateRange(from, to);
  }

  /** Dựng điều kiện từ hai form hiện tại (tìm nhanh + lọc nâng cao); nút cây do facade ghép thêm. */
  private buildCriteria(): DocRegisterSearchCriteria {
    const filter = this.filterForm.getRawValue();
    return {
      // Chuẩn hóa như `DocRegisterService.toFilter`: khoảng trắng thừa không phải điều kiện mới (khỏi tìm lại và về trang đầu).
      keyword: (this.quickForm.getRawValue().keyword ?? '').trim().replace(/\s+/g, ' '),
      warehouseId: filter.warehouseId,
      supplierId: filter.supplierId,
      inspectionOrg: filter.inspectionOrg,
      goodsCategoryId: filter.goodsCategoryId,
      goodsId: filter.goodsId,
      contractNo: filter.contractNo,
      bidPackage: filter.bidPackage,
      docDateFrom: toApiDate(filter.docDateFrom),
      docDateTo: toApiDate(filter.docDateTo),
    };
  }

  /**
   * Tìm theo điều kiện hiện tại. `onlyIfChanged` dành cho lần tìm tự động (ngừng gõ): điều kiện không đổi so với lần tìm
   * trước (vd vừa bấm Enter xong) thì bỏ qua, khỏi gọi trùng.
   */
  private runSearch(onlyIfChanged = false): void {
    const criteria = this.buildCriteria();
    const key = JSON.stringify(criteria);
    if (onlyIfChanged && key === this.lastSearchKey) {
      return;
    }
    this.lastSearchKey = key;
    this.facade.search(criteria);
  }
}
