import { Injectable, inject, signal } from '@angular/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { DynamicDialogRef } from 'primeng/dynamicdialog';
import { GoodsAttributeFormDialogComponent } from './components/goods-attribute-form-dialog/goods-attribute-form-dialog.component';
import { GoodsAttributeImportDialogComponent } from './components/goods-attribute-import-dialog/goods-attribute-import-dialog.component';
import {
  GOODS_ATTRIBUTE_DEFAULT_SORT,
  getDataTypeOptions,
  getGoodsCategoryOptions,
  normalizeDataType,
  OptionItem,
} from './constants/goods-attribute.const';
import {
  GoodsAttribute,
  GoodsAttributeDialogMode,
  GoodsAttributeSearchCriteria,
  GoodsAttributeSearchParams,
} from './dto/goods-attribute.dto';
import { GoodsAttributeService } from './services/goods-attribute.service';
import { GoodsAttributeStore } from './store/goods-attribute.store';

@Injectable()
export class GoodsAttributeFacade extends FacadeRegistry {
  private readonly service = inject(GoodsAttributeService);
  private readonly store = inject(GoodsAttributeStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: GoodsAttributeSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  readonly dataTypeOptions = getDataTypeOptions(this.translate);
  readonly goodsCategoryOptions = signal<OptionItem<number | null>[]>(getGoodsCategoryOptions(this.translate));
  override init(): void {
    // `refresh = true`: service là root + shareReplay ⇒ không ép tải lại thì loại hàng hoá thêm/sửa ở màn
    // Danh mục loại hàng hóa không bao giờ hiện ở đây tới khi F5. Dialog mở trong màn vẫn dùng bản cache.
    this.service.getGoodsCategoryOptions(true).subscribe({
      next: (opts) => this.goodsCategoryOptions.set(opts),
    });
    this.fetchList();
  }

  /**
   * Facade khai ở `providers` của ROUTE ⇒ sống qua các lần rời/quay lại màn. Phải xoá điều kiện lọc,
   * kẻo quay lại màn ô tìm kiếm trống mà lưới vẫn lọc theo từ khoá cũ (xem ApDomainFacade.destroy).
   */
  override destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  fetchList(): void {
    this.store.setLoading(true);

    const params: GoodsAttributeSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.search(params).subscribe({
      next: (res) => {
        this.store.setList(res.content || [], res.totalElements || 0);
        this.store.setLoading(false);
      },
      error: () => {
        this.store.setList([], 0);
        this.store.setLoading(false);
      },
    });
  }

  search(criteria: GoodsAttributeSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  /**
   * Bỏ điều kiện lọc, về trang 1, sort mặc định. `keep` = điều kiện còn giữ lại
   * (nút Làm mới giữ từ khoá tìm nhanh); thêm mới / nhân bản thì bỏ hết.
   */
  resetFilter(keep: GoodsAttributeSearchCriteria = {}): void {
    this.currentCriteria = keep;
    this.store.setCurrentPage(1);
    this.store.setSort(GOODS_ATTRIBUTE_DEFAULT_SORT.sortField, GOODS_ATTRIBUTE_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /**
   * Thêm mới / nhân bản thành công → bỏ hết điều kiện lọc, về trang 1, sort mặc định
   * (`createdAt DESC`) để bản ghi vừa tạo nằm ngay dòng đầu. `onCreated` để màn danh sách xoá
   * nốt giá trị trên ô lọc (form nằm ở component, không ở facade).
   */
  openFormDialog(mode: GoodsAttributeDialogMode, editData?: GoodsAttribute, onCreated?: () => void): void {
    setTimeout(() => {
      this.showFormDialog(mode, editData, onCreated);
    }, 0);
  }

  private showFormDialog(mode: GoodsAttributeDialogMode, editData?: GoodsAttribute, onCreated?: () => void): void {
    this.dialogService
      .openDialog(GoodsAttributeFormDialogComponent, { mode, editData }, { width: '880px', dismissableMask: true })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        if (mode === 'edit') {
          this.toastService.success(this.translate.instant('goodsAttribute.message.updateSuccess'));
          this.fetchList();
          return;
        }
        this.toastService.success(this.translate.instant('goodsAttribute.message.createSuccess'));
        onCreated?.();
        this.resetFilter();
      });
  }

  openDetailDialog(row: GoodsAttribute): void {
    this.showDetailDialog(row);
  }

  private showDetailDialog(row: GoodsAttribute): void {
    this.dialogService
      .openDialog(GoodsAttributeFormDialogComponent, { mode: 'view', editData: row }, { width: '880px', dismissableMask: true })
      .subscribe();
  }

  confirmDelete(row: GoodsAttribute): void {
    const title = this.translate.instant('goodsAttribute.message.deleteTitle');
    const description = this.translate.instant('goodsAttribute.message.deleteConfirm');

    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title,
        description,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.confirm',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.id!).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('goodsAttribute.message.deleteSuccess'));
              this.fetchList();
            },
            error: () => {
              // AppInterceptor đã tự động hiển thị toast lỗi từ backend
            },
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  openImportDialog(): void {
    this.dialogService.openDialog(GoodsAttributeImportDialogComponent, {}, { width: '640px', dismissableMask: true }).subscribe((result) => {
      if (result) {
        this.fetchList();
      }
    });
  }

  exportExcel(): void {
    const params: GoodsAttributeSearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };

    this.service.exportExcel(params).subscribe({
      next: (blob: Blob) => {
        const url = window.URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `Danh_muc_thuoc_tinh_hang_hoa_${new Date().toISOString().slice(0, 10)}.xlsx`;
        link.click();
        window.URL.revokeObjectURL(url);
        this.toastService.success(this.translate.instant('goodsAttribute.message.exportSuccess'));
      },
      error: (err) => {
        this.toastService.error(err?.error?.message || this.translate.instant('goodsAttribute.message.exportError'));
      },
    });
  }

  getDataTypeLabel(val?: string): string {
    if (!val) {
      return '';
    }
    const norm = normalizeDataType(val);
    const opt = this.dataTypeOptions.find((x) => x.value === norm);
    return opt ? opt.label : val;
  }

  getGoodsCategoryLabel(row?: GoodsAttribute): string {
    const categoryId = row?.goodsCategoryId;
    if (categoryId && categoryId !== 0) {
      const opt = this.goodsCategoryOptions().find((x) => x.value === categoryId);
      if (opt) {
        return opt.label;
      }
    }
    const categoryName = row?.goodsCategoryName;
    const categoryCode = row?.goodsCategoryCode;
    if (categoryName) {
      return this.service.resolveGoodsLabel(categoryCode, categoryName);
    }
    return this.translate.instant('goodsAttribute.goodsCategoryOptions.all') || 'Tất cả';
  }
}
