import { inject, Injectable, signal } from '@angular/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { saveAs } from 'file-saver';
import { catchError, finalize, of, switchMap, tap, type Subscription } from 'rxjs';
import { MinistryOpeningStockFormDialogComponent } from './components/ministry-opening-stock-form-dialog/ministry-opening-stock-form-dialog.component';
import { MinistryOpeningStockImportDialogComponent } from './components/ministry-opening-stock-import-dialog/ministry-opening-stock-import-dialog.component';
import {
  MINISTRY_OPENING_STOCK_EMPTY_FILTER,
  MINISTRY_OPENING_STOCK_EXPORT_FILE_NAME,
} from './constants/ministry-opening-stock.const';
import type {
  OpeningStockDialogMode,
  OpeningStockDto,
  OpeningStockFilter,
  OpeningStockImportResult,
  OpeningStockOption,
  OpeningStockSaveResult,
} from './dto/ministry-opening-stock.dto';
import { MinistryOpeningStockOptionService } from './services/ministry-opening-stock-option.service';
import { MinistryOpeningStockService } from './services/ministry-opening-stock.service';
import { MinistryOpeningStockStore } from './store/ministry-opening-stock.store';

/**
 * Điều phối màn **Tồn kho ban đầu của Bộ/Ngành** (menu Bộ/ngành): nạp danh mục, tìm kiếm/phân trang, mở popup
 * Thêm/Sửa/Xem/Nhập file, Xuất Excel, Xóa. Form lọc nằm ở component, facade chỉ giữ điều kiện đã áp dụng.
 */
@Injectable()
export class MinistryOpeningStockFacade extends FacadeRegistry {
  private readonly service = inject(MinistryOpeningStockService);
  private readonly optionService = inject(MinistryOpeningStockOptionService);
  private readonly store = inject(MinistryOpeningStockStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly toastService = inject(ToastService);
  private readonly translate = inject(TranslateService);
  private readonly feedback = inject(CrudFeedbackService);

  private listRequest?: Subscription;
  private categoryRequest?: Subscription;
  private goodsRequest?: Subscription;
  private warehouseRequest?: Subscription;

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly params = this.store.getParams;
  readonly ministryOptions = this.store.getMinistryOptions;
  readonly goodsCategoryOptions = this.store.getGoodsCategoryOptions;
  readonly goodsOptions = this.store.getGoodsOptions;
  readonly warehouseOptions = this.store.getWarehouseOptions;
  readonly goodsCategoryLoading = this.store.getGoodsCategoryLoading;
  readonly goodsLoading = this.store.getGoodsLoading;
  /** Đang xuất Excel — nút Xuất chuyển sang trạng thái loading, chặn bấm chồng. */
  readonly exporting = signal<boolean>(false);

  /** Bộ/Ngành mặc định = Bộ đầu danh sách (màn KHÔNG hiện tất cả khi vừa mở). */
  get defaultMinistryId(): number | null {
    return this.store.getMinistryOptions()[0]?.value ?? null;
  }

  /**
   * Nạp tham số N/M + danh mục rồi mới tìm: lọc sẵn theo Bộ mặc định. Nạp danh mục lỗi thì vẫn tìm (không lọc Bộ).
   *
   * @param onReady nhận Bộ mặc định để component gán vào ô lọc (form nằm ở component).
   */
  init(onReady?: (defaultMinistryId: number | null) => void): void {
    this.service.getParams().subscribe({ next: (params) => this.store.setParams(params) });
    this.optionService
      .warehouseTree()
      .pipe(
        tap((roots) => this.store.setWarehouseTree(roots)),
        switchMap(() => this.optionService.ministries()),
      )
      .subscribe({
        next: (options) => {
          this.store.setMinistryOptions(options);
          const defaultMinistryId = this.defaultMinistryId;
          this.store.setFilter({ ...this.store.getFilter(), ministryId: defaultMinistryId });
          onReady?.(defaultMinistryId);
          this.fetchList();
        },
        error: () => this.fetchList(),
      });
  }

  /**
   * Facade khai ở `providers` của ROUTE ⇒ sống qua các lần rời/quay lại màn. Phải xóa điều kiện lọc, kẻo quay lại
   * ô tìm kiếm trống mà lưới vẫn lọc theo từ khóa cũ.
   */
  destroy(): void {
    this.listRequest?.unsubscribe();
    this.categoryRequest?.unsubscribe();
    this.goodsRequest?.unsubscribe();
    this.warehouseRequest?.unsubscribe();
    this.store.reset();
  }

  // ------------------------------------------------------------------ cascade combobox lọc

  /** Đổi Bộ/Ngành ⇒ dựng lại Kho dự trữ + nạp lại Danh mục hàng của Bộ đó (Tên hàng bị xóa). */
  onMinistryChanged(ministryId: number | null): void {
    this.categoryRequest?.unsubscribe();
    this.goodsRequest?.unsubscribe();
    this.store.setGoodsCategoryOptions([]);
    this.store.setGoodsOptions([]);
    this.store.setWarehouseOptions([]);
    this.store.setGoodsCategoryLoading(true);
    this.categoryRequest = this.optionService
      .goodsCategories(ministryId, true)
      .pipe(
        catchError(() => of([] as OpeningStockOption[])),
        finalize(() => this.store.setGoodsCategoryLoading(false)),
      )
      .subscribe((options) => this.store.setGoodsCategoryOptions(options));
    // Danh mục về "Tất cả" ⇒ Tên hàng = hàng của mọi danh mục thuộc Bộ mới; Kho = mọi kho của Bộ mới.
    this.loadGoods(null, ministryId);
    this.loadWarehouses(ministryId, null, null);
  }

  /**
   * Đổi Danh mục hàng ⇒ nạp lại Tên hàng: chọn danh mục thì hàng của danh mục đó, để "Tất cả" thì hàng của mọi danh mục
   * thuộc Bộ đang chọn.
   */
  onGoodsCategoryChanged(goodsCategoryId: number | null, ministryId: number | null): void {
    this.loadGoods(goodsCategoryId, ministryId);
    this.loadWarehouses(ministryId, goodsCategoryId, null);
  }

  /** Đổi Tên hàng ⇒ nạp lại Kho dự trữ: chỉ kho đã có tồn kho của hàng đó (chưa chọn hàng thì theo Danh mục / Bộ). */
  onGoodsChanged(goodsId: number | null, goodsCategoryId: number | null, ministryId: number | null): void {
    this.loadWarehouses(ministryId, goodsCategoryId, goodsId);
  }

  private loadWarehouses(ministryId: number | null, goodsCategoryId: number | null, goodsId: number | null): void {
    this.warehouseRequest?.unsubscribe();
    this.store.setWarehouseOptions([]);
    this.warehouseRequest = this.optionService
      .warehouses(ministryId, goodsCategoryId, goodsId)
      .pipe(catchError(() => of([] as OpeningStockOption[])))
      .subscribe((options) => this.store.setWarehouseOptions(options));
  }

  private loadGoods(goodsCategoryId: number | null, ministryId: number | null): void {
    this.goodsRequest?.unsubscribe();
    this.store.setGoodsOptions([]);
    this.store.setGoodsLoading(true);
    this.goodsRequest = this.optionService
      .goods(goodsCategoryId, ministryId, true)
      .pipe(
        catchError(() => of([] as OpeningStockOption[])),
        finalize(() => this.store.setGoodsLoading(false)),
      )
      .subscribe((options) => this.store.setGoodsOptions(options));
  }

  // ------------------------------------------------------------------ tìm kiếm / phân trang

  search(filter: OpeningStockFilter): void {
    this.store.setFilter(filter);
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  /** Làm mới: bỏ mọi điều kiện, Bộ/Ngành về Bộ mặc định (không về Tất cả). Trả Bộ mặc định để component gán lại form. */
  resetFilter(): number | null {
    const defaultMinistryId = this.defaultMinistryId;
    this.store.setFilter({ ...MINISTRY_OPENING_STOCK_EMPTY_FILTER, ministryId: defaultMinistryId });
    this.store.setCurrentPage(1);
    this.fetchList();
    return defaultMinistryId;
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage ?? 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  fetchList(): void {
    this.listRequest?.unsubscribe();
    this.store.setList([], 0);
    this.store.setLoading(true);
    this.listRequest = this.service
      .search(this.store.getFilter(), this.store.getCurrentPage(), this.store.getPageSize())
      .pipe(finalize(() => this.store.setLoading(false)))
      .subscribe({
        next: (response) => this.store.setList(response.content, response.totalElements),
      });
  }

  // ------------------------------------------------------------------ popup / thao tác

  /** Chỉ cho Sửa/Xóa khi BE báo `editable` (chưa quá M ngày kể từ ngày tạo). */
  canModify(row: OpeningStockDto): boolean {
    return row.editable !== false;
  }

  /**
   * @param defaultMinistryId Thêm mới chọn sẵn Bộ đang lọc ở danh sách.
   * @param onCreated chạy sau khi THÊM MỚI thành công — màn xóa điều kiện lọc để bản ghi mới (id lớn nhất) nằm đầu.
   */
  openFormDialog(
    mode: OpeningStockDialogMode,
    record?: OpeningStockDto,
    defaultMinistryId?: number | null,
    onCreated?: () => void,
  ): void {
    this.dialogService
      .openDialog(
        MinistryOpeningStockFormDialogComponent,
        {
          mode,
          record,
          ministryOptions: this.store.getMinistryOptions(),
          defaultMinistryId: defaultMinistryId ?? this.defaultMinistryId,
          params: this.store.getParams(),
        },
        { width: '860px', dismissableMask: false },
      )
      .subscribe((result: unknown) => {
        const saved = result as OpeningStockSaveResult | null | undefined;
        if (!saved) {
          return;
        }
        this.toastService.success(
          this.translate.instant(
            saved.isEdit ? 'ministryOpeningStock.message.updateSuccess' : 'ministryOpeningStock.message.createSuccess',
          ),
        );
        if (saved.isEdit) {
          this.fetchList();
          return;
        }
        onCreated?.();
      });
  }

  openImportDialog(): void {
    this.dialogService
      .openDialog(MinistryOpeningStockImportDialogComponent, {}, { width: '560px', dismissableMask: true })
      .subscribe((result: unknown) => this.handleImportResult(result as OpeningStockImportResult | null));
  }

  /** Md: modal "Bạn có chắc chắn muốn xóa bản ghi không?" — [Quay lại] · [Xác nhận], xóa cứng. */
  confirmDelete(row: OpeningStockDto): void {
    if (row.id == null) {
      return;
    }
    const id = row.id;
    this.feedback.confirm({
      titleKey: 'common.deleteTitle',
      descriptionKey: 'ministryOpeningStock.message.deleteConfirm',
      iconType: DIALOG_ICON_ENUM.DELETE,
      onConfirm: () =>
        this.service.delete(id).subscribe({
          next: () => {
            this.feedback.showSuccess('ministryOpeningStock.message.deleteSuccess');
            this.fetchList();
          },
        }),
    });
  }

  /** Xuất toàn bộ kết quả theo điều kiện lọc đang áp dụng. */
  exportExcel(): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.service
      .exportList(this.store.getFilter())
      .pipe(finalize(() => this.exporting.set(false)))
      .subscribe({
        next: (blob) => {
          saveAs(blob, MINISTRY_OPENING_STOCK_EXPORT_FILE_NAME);
          this.toastService.success(this.translate.instant('ministryOpeningStock.message.exportSuccess'));
        },
      });
  }

  // ------------------------------------------------------------------ nội bộ

  private handleImportResult(result: OpeningStockImportResult | null): void {
    if (!result) {
      return;
    }
    if (result.imported > 0) {
      this.store.setCurrentPage(1);
      this.fetchList();
    }
    // Chỉ MỘT toast: có dòng lỗi thì cảnh báo (BE đã gộp "Đã nhập X/Y… N dòng lỗi" vào message), không thì báo thành công.
    if (result.skipped > 0) {
      this.toastService.warn(
        result.message ||
          this.translate.instant('ministryOpeningStock.message.importHasErrors', { count: result.skipped }),
      );
    } else if (result.imported > 0) {
      this.toastService.success(
        result.message ||
          this.translate.instant('ministryOpeningStock.message.importSuccess', { count: result.imported }),
      );
    }
  }
}
