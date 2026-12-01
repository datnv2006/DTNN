import { CommonModule } from '@angular/common';
import {
  ChangeDetectionStrategy,
  Component,
  DestroyRef,
  inject,
  signal,
  type OnInit,
  type TemplateRef,
  ViewChild,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule } from '@angular/forms';
import {
  CDTNNPaginatorModule,
  CDTNNTableModule,
  CmmButtonComponent,
  CmmDatepickerComponent,
  CmmHeadingDirective,
  CmmSearchInputComponent,
  CmmSelectComponent,
  CmmTextDirective,
  type CDTNNPaginatorState,
  type ColumnDefinition,
} from '@cdtnn-core/ui';
import { RowActionsComponent } from '@components/row-actions/row-actions.component';
import { TranslatePipe } from '@ngx-translate/core';
import { formatDate, toApiDate } from '@utils/format-date';
import { formatNumber } from '@utils/format-number';
import { debounceTime, distinctUntilChanged } from 'rxjs';
import {
  MINISTRY_OPENING_STOCK_PAGE_SIZE_OPTIONS,
  MINISTRY_OPENING_STOCK_QUICK_SEARCH_DEBOUNCE_MS,
} from '../../constants/ministry-opening-stock.const';
import type { OpeningStockDto } from '../../dto/ministry-opening-stock.dto';
import { MinistryOpeningStockFacade } from '../../ministry-opening-stock.facade';
import { MINISTRY_OPENING_STOCK_LIST_COLUMNS } from './ministry-opening-stock-list.const';

/** Màn **Tồn kho ban đầu của Bộ/Ngành** (menu Bộ/ngành › Tồn kho ban đầu của Bộ/Ngành). */
@Component({
  selector: 'dtnn-ministry-opening-stock-list',
  standalone: true,
  imports: [
    CommonModule,
    ReactiveFormsModule,
    TranslatePipe,
    CmmSearchInputComponent,
    CmmDatepickerComponent,
    CmmButtonComponent,
    CmmHeadingDirective,
    CmmSelectComponent,
    CmmTextDirective,
    CDTNNTableModule,
    CDTNNPaginatorModule,
    RowActionsComponent,
  ],
  templateUrl: './ministry-opening-stock-list.component.html',
  styleUrl: './ministry-opening-stock-list.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class MinistryOpeningStockListComponent implements OnInit {
  private readonly fb = inject(FormBuilder);
  private readonly destroyRef = inject(DestroyRef);
  readonly facade = inject(MinistryOpeningStockFacade);


  @ViewChild('dateColTemplate', { static: true }) dateColTemplate!: TemplateRef<unknown>;
  @ViewChild('dateTimeColTemplate', { static: true }) dateTimeColTemplate!: TemplateRef<unknown>;
  @ViewChild('numberColTemplate', { static: true }) numberColTemplate!: TemplateRef<unknown>;
  @ViewChild('actionColTemplate', { static: true }) actionColTemplate!: TemplateRef<unknown>;

  readonly pageSizeOptions = MINISTRY_OPENING_STOCK_PAGE_SIZE_OPTIONS;
  /** Md: panel Lọc nâng cao MỞ SẴN khi vào màn. */
  readonly advancedFilterVisible = signal(true);

  readonly quickForm = this.fb.group({ keyword: [''] });
  /** Từ khóa tìm nhanh ĐÃ áp dụng — để lọc-khi-gõ không gọi lại API khi từ khóa không đổi (vd sau Enter, ×, Làm mới). */
  private lastQuickKeyword = '';
  readonly filterForm = this.fb.group({
    // null = lựa chọn "Tất cả" (allLabel) của cmm-select
    ministryId: [null as number | null],
    goodsCategoryId: [null as number | null],
    goodsId: [null as number | null],
    warehouseId: [null as number | null],
    openingDateFrom: [null as Date | null],
    openingDateTo: [null as Date | null],
  });

  columns: ColumnDefinition[][] = [];

  ngOnInit(): void {
    this.columns = MINISTRY_OPENING_STOCK_LIST_COLUMNS({
      date: this.dateColTemplate,
      dateTime: this.dateTimeColTemplate,
      number: this.numberColTemplate,
      action: this.actionColTemplate,
    });
    this.destroyRef.onDestroy(() => this.facade.destroy());
    this.watchMinistrySelection();
    this.watchGoodsCategorySelection();
    this.watchGoodsSelection();
    this.watchQuickSearch();
    // Danh sách KHÔNG hiện tất cả: lọc sẵn theo Bộ mặc định (Bộ đầu danh sách).
    this.facade.init((defaultMinistryId) => this.filterForm.controls.ministryId.setValue(defaultMinistryId));
  }

  toggleAdvancedFilter(): void {
    this.advancedFilterVisible.update((visible) => !visible);
  }

  handleSearch(): void {
    const keyword = this.quickForm.controls.keyword.value?.trim() ?? '';
    this.lastQuickKeyword = keyword;
    const filter = this.filterForm.getRawValue();
    this.facade.search({
      keyword,
      ministryId: filter.ministryId ?? null,
      warehouseId: filter.warehouseId ?? null,
      goodsCategoryId: filter.goodsCategoryId ?? null,
      goodsId: filter.goodsId ?? null,
      openingDateFrom: toApiDate(filter.openingDateFrom) ?? '',
      openingDateTo: toApiDate(filter.openingDateTo) ?? '',
    });
  }

  /** Làm mới: xóa điều kiện lọc, Bộ/Ngành về Bộ mặc định (không về Tất cả) rồi tìm lại. */
  handleReset(): void {
    const defaultMinistryId = this.facade.resetFilter();
    this.lastQuickKeyword = '';
    this.quickForm.reset({ keyword: '' });
    this.filterForm.reset({
      ministryId: defaultMinistryId,
      goodsCategoryId: null,
      goodsId: null,
      warehouseId: null,
      openingDateFrom: null,
      openingDateTo: null,
    });
  }

  handlePageChange(event: CDTNNPaginatorState): void {
    this.facade.changePage(event);
  }

  handleAdd(): void {
    // Thêm mới: chọn sẵn Bộ đang lọc; xong thì bỏ hết điều kiện lọc để bản ghi vừa tạo nằm đầu danh sách.
    this.facade.openFormDialog('add', undefined, this.filterForm.controls.ministryId.value, () => this.handleReset());
  }

  handleView(row: OpeningStockDto): void {
    this.facade.openFormDialog('view', row);
  }

  handleEdit(row: OpeningStockDto): void {
    this.facade.openFormDialog('edit', row);
  }

  handleDelete(row: OpeningStockDto): void {
    this.facade.confirmDelete(row);
  }

  handleImport(): void {
    this.facade.openImportDialog();
  }

  handleExport(): void {
    this.facade.exportExcel();
  }

  displayDate(value: string | null): string {
    return formatDate(value, false);
  }

  displayDateTime(value: string | null): string {
    return formatDate(value, true);
  }

  displayNumber(value: number | null): string {
    return formatNumber(value, 0);
  }

  /** Đổi Bộ/Ngành ⇒ bỏ Danh mục hàng + Kho cũ, facade nạp lại danh sách của Bộ mới. */
  private watchMinistrySelection(): void {
    this.filterForm.controls.ministryId.valueChanges
      .pipe(distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((ministryId) => {
        this.filterForm.controls.goodsCategoryId.reset(null);
        this.filterForm.controls.goodsId.reset(null);
        this.filterForm.controls.warehouseId.reset(null);
        this.facade.onMinistryChanged(ministryId);
      });
  }

  /** Đổi Danh mục hàng ⇒ bỏ Tên hàng cũ, facade nạp lại Tên hàng theo danh mục. */
  private watchGoodsCategorySelection(): void {
    this.filterForm.controls.goodsCategoryId.valueChanges
      .pipe(distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((goodsCategoryId) => {
        this.filterForm.controls.goodsId.reset(null);
        this.filterForm.controls.warehouseId.reset(null);
        this.facade.onGoodsCategoryChanged(goodsCategoryId, this.filterForm.controls.ministryId.value);
      });
  }

  /** Đổi Tên hàng ⇒ bỏ Kho cũ, facade nạp lại Kho dự trữ: chỉ kho đã có tồn kho của hàng đó. */
  private watchGoodsSelection(): void {
    this.filterForm.controls.goodsId.valueChanges
      .pipe(distinctUntilChanged(), takeUntilDestroyed(this.destroyRef))
      .subscribe((goodsId) => {
        this.filterForm.controls.warehouseId.reset(null);
        const { goodsCategoryId, ministryId } = this.filterForm.getRawValue();
        this.facade.onGoodsChanged(goodsId, goodsCategoryId, ministryId);
      });
  }

  /**
   * Md: ô tìm nhanh "gõ tới đâu lọc tới đó". Chờ người dùng ngừng gõ {@link MINISTRY_OPENING_STOCK_QUICK_SEARCH_DEBOUNCE_MS}
   * ms rồi tìm lại (về trang 1, cùng điều kiện lọc nâng cao đang chọn như khi bấm Enter). Từ khóa không đổi so với lần đã áp
   * dụng thì bỏ qua — nên Enter, nút ×, Làm mới không bị gọi API thêm một lần.
   */
  private watchQuickSearch(): void {
    this.quickForm.controls.keyword.valueChanges
      .pipe(debounceTime(MINISTRY_OPENING_STOCK_QUICK_SEARCH_DEBOUNCE_MS), takeUntilDestroyed(this.destroyRef))
      .subscribe((value) => {
        if ((value ?? '').trim() !== this.lastQuickKeyword) {
          this.handleSearch();
        }
      });
  }
}
