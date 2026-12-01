import { inject, Injectable, signal } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { formatDate } from '@utils/format-date';
import { saveAs } from 'file-saver';
import { finalize, timeout } from 'rxjs';
import { AP_DOMAIN_COMMON_STATUS_TYPE } from '../ap-domain/constants/ap-domain.const';
import { ApDomainService } from '../ap-domain/services/ap-domain.service';
import { GoodsCategoryFormDialogComponent } from './components/goods-category-form-dialog/goods-category-form-dialog.component';
import { GoodsCategoryImportDialogComponent } from './components/goods-category-import-dialog/goods-category-import-dialog.component';
import {
  DEFAULT_MINISTRY_OPTIONS,
  GOODS_CATEGORY_DEFAULT_SORT,
  GOODS_CATEGORY_PURPOSE_TYPE,
} from './constants/goods-category.const';
import {
  GoodsCategoryDialogMode,
  GoodsCategoryDto,
  GoodsCategoryImportResultDto,
  GoodsCategorySearchParams,
} from './dto/goods-category.dto';
import { GoodsCategoryService } from './services/goods-category.service';
import { GoodsCategoryStore } from './store/goods-category.store';

export { DEFAULT_MINISTRY_OPTIONS } from './constants/goods-category.const';

/** Mã bộ ngành: mảng giữ nguyên; chuỗi tách theo `,` hoặc `;`, bỏ khoảng trắng và mục rỗng. */
function toMinistryCodeList(ministryCodes: string[] | string): string[] {
  if (Array.isArray(ministryCodes)) {
    return ministryCodes;
  }
  // Giữ fallback cũ: dữ liệu runtime không phải chuỗi (vd số, null) ⇒ danh sách rỗng.
  if (typeof ministryCodes !== 'string') {
    return [];
  }
  return ministryCodes
    .split(/[,;]/)
    .map((s) => s.trim())
    .filter(Boolean);
}

@Injectable()
export class GoodsCategoryFacade extends FacadeRegistry {
  private readonly service = inject(GoodsCategoryService);
  private readonly apDomainService = inject(ApDomainService);
  private readonly store = inject(GoodsCategoryStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: Partial<GoodsCategorySearchParams> = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly ministryOptions = this.store.getMinistryOptions;
  readonly goodsClassOptions = this.store.getGoodsClassOptions;
  readonly purposeOptions = this.store.getPurposeOptions;
  readonly statusOptions = this.store.getStatusOptions;
  readonly slowResponse = signal<boolean>(false);
  /** Đang xuất Excel — bật overlay chặn thao tác (DTNN_2026_PM-132). */
  readonly exporting = signal<boolean>(false);

  init(): void {
    this.loadMinistryOptions();
    this.loadPurposeOptions();
    this.loadStatusOptions();
    this.loadGoodsClassOptions();
    this.fetchList();
  }

  /**
   * Facade khai ở `providers` của ROUTE ⇒ sống qua các lần rời/quay lại màn. Phải xoá điều kiện lọc,
   * kẻo quay lại màn ô tìm kiếm trống mà lưới vẫn lọc theo từ khoá cũ (xem ApDomainFacade.destroy).
   */
  destroy(): void {
    this.currentCriteria = {};
    this.store.reset();
  }

  loadGoodsClassOptions(): void {
    this.service.getActiveGoodsClassNames().subscribe({
      next: (names) => {
        if (names?.length) {
          this.store.setGoodsClassOptions(names.map((name) => ({ value: name, label: name })));
        } else {
          this.store.setGoodsClassOptions([]);
        }
      },
      error: () => this.store.setGoodsClassOptions([]),
    });
  }

  /**
   * Dropdown **Trạng thái** nạp từ `AP_DOMAIN` TYPE=`CATSTATUS` — cùng nguồn với màn
   * *Danh mục dùng chung* và *Quản lý chiến lược*, dùng chung hằng số
   * `AP_DOMAIN_COMMON_STATUS_TYPE` để 3 màn không trôi khỏi nhau.
   *
   * Trước 23/09 chỗ này hardcode `{Hiệu lực:1, Hết hiệu lực:0}` thẳng trong template.
   *
   * Dữ liệu `CATSTATUS` trong DB DEV từng ĐẢO TÊN so với sheet nguồn PB8 (CODE='0' mang
   * tên *Hiệu lực*) ⇒ chọn *Hiệu lực* trả về đúng bản ghi đã hết hiệu lực mà không có gì
   * báo lỗi. Đã vá 2026-09-23 bằng `Document/database/fix-ap-domain-catstatus-dao-ten.py`;
   * nay CODE/VALUE `1` = Hiệu lực, khớp `GOODS_CATEGORY.STATUS` và badge cột Trạng thái.
   */
  loadStatusOptions(): void {
    this.apDomainService.getByTypeActive(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
      next: (rows) =>
        this.store.setStatusOptions(
          (rows ?? []).map((row) => ({ value: Number(row.value ?? row.code), label: row.name })),
        ),
      error: () => this.store.setStatusOptions([]),
    });
  }

  /**
   * Dropdown **Mục đích** nạp từ `AP_DOMAIN` TYPE=`PURPOSE` (BAO_QUAN / DU_TRU / KHAC) — cùng cách
   * nạp với Bộ/ngành. Nhãn lấy thẳng `NAME`. API lỗi ⇒ rỗng (không hardcode che việc chưa nạp được).
   */
  loadPurposeOptions(): void {
    this.apDomainService.getByTypeActive(GOODS_CATEGORY_PURPOSE_TYPE).subscribe({
      next: (rows) => this.store.setPurposeOptions((rows ?? []).map((row) => ({ value: row.code, label: row.name }))),
      error: () => this.store.setPurposeOptions([]),
    });
  }

  /**
   * Nhãn cột Mục đích ở danh sách: luôn là nhãn `AP_DOMAIN` (KHAC ⇒ chỉ "Khác"), KHÔNG bao giờ
   * hiện văn bản tự nhập `purposeOther`. Chưa nạp được danh mục thì rơi về mã.
   */
  formatPurposeDisplay(purpose?: string | null): string {
    if (!purpose) {
      return '—';
    }
    return this.store.getPurposeOptions().find((o) => o.value === purpose)?.label ?? purpose;
  }

  loadMinistryOptions(): void {
    this.apDomainService.getByTypeActive('MINISTRY').subscribe({
      next: (rows) => {
        if (rows?.length) {
          const options = rows.map((row) => ({
            value: row.code,
            label: `${row.code} - ${row.name}`,
          }));
          this.store.setMinistryOptions(options);
        } else {
          this.store.setMinistryOptions(DEFAULT_MINISTRY_OPTIONS);
        }
      },
      error: () => this.store.setMinistryOptions(DEFAULT_MINISTRY_OPTIONS),
    });
  }

  formatMinistryDisplay(ministryCodes?: string[] | string): string {
    if (!ministryCodes) {
      return '—';
    }
    const codes = toMinistryCodeList(ministryCodes);
    if (!codes.length) {
      return '—';
    }

    const opts = this.store.getMinistryOptions();
    const labels = codes.map((c) => {
      const opt = opts.find((o) => o.value === c);
      return opt ? opt.label : c;
    });

    if (labels.length <= 2) {
      return labels.join('; ');
    }
    return `${labels.slice(0, 2).join('; ')}; ...`;
  }

  formatMinistryFull(ministryCodes?: string[] | string): string {
    if (!ministryCodes) {
      return '—';
    }
    const codes = toMinistryCodeList(ministryCodes);
    if (!codes.length) {
      return '—';
    }

    const opts = this.store.getMinistryOptions();
    return codes
      .map((c) => {
        const opt = opts.find((o) => o.value === c);
        return opt ? opt.label : c;
      })
      .join('; ');
  }

  formatDate(dateVal?: string | null): string {
    return formatDate(dateVal) || '—';
  }

  search(criteria: Partial<GoodsCategorySearchParams>): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  /**
   * Bỏ điều kiện lọc, về trang 1, sort mặc định. `keep` = điều kiện còn giữ lại
   * (nút Làm mới giữ từ khoá tìm nhanh); thêm mới / nhân bản thì bỏ hết.
   */
  resetFilter(keep: Partial<GoodsCategorySearchParams> = {}): void {
    this.currentCriteria = keep;
    this.store.setCurrentPage(1);
    this.store.setSort(GOODS_CATEGORY_DEFAULT_SORT.sortField, GOODS_CATEGORY_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  /**
   * Sắp xếp theo cột — DTNN_2026_PM-133.
   * Sự kiện từ p-table: { field: string; order: 1 | -1 }. Sắp xếp chạy phía server
   * nên phải nạp lại danh sách và về trang 1.
   */
  changeSort(event: { field?: string; order?: number } | null | undefined): void {
    const field = event?.field;
    if (!field) {
      return;
    }
    const direction = event?.order === -1 ? 'DESC' : 'ASC';
    if (this.store.getSortField() === field && this.store.getSortDirection() === direction) {
      return;
    }
    this.store.setSort(field, direction);
    this.store.setCurrentPage(1);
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
  openFormDialog(mode: GoodsCategoryDialogMode, editData?: GoodsCategoryDto, onCreated?: () => void): void {
    this.dialogService
      .openDialog(
        GoodsCategoryFormDialogComponent,
        {
          mode,
          editData,
          ministryOptions: this.store.getMinistryOptions(),
          purposeOptions: this.store.getPurposeOptions(),
        },
        { width: '680px', dismissableMask: true },
      )
      .subscribe((res: unknown) => {
        const result = res as { action?: string; isEdit?: boolean } | null | undefined;
        if (result) {
          if (result.action === 'deleted') {
            this.loadGoodsClassOptions();
            this.fetchList();
            return;
          }
          const isEditResult = Boolean(result.isEdit || mode === 'edit');
          const messageKey = isEditResult
            ? 'goodsCategory.message.updateSuccess'
            : 'goodsCategory.message.createSuccess';
          this.toastService.success(this.translate.instant(messageKey));
          this.loadGoodsClassOptions();
          if (isEditResult) {
            this.fetchList();
            return;
          }
          onCreated?.();
          this.resetFilter();
        }
      });
  }

  openImportDialog(): void {
    this.dialogService
      .openDialog(GoodsCategoryImportDialogComponent, {}, { width: '560px', dismissableMask: true })
      .subscribe((result: unknown) => this.handleImportResult(result));
  }

  private handleImportResult(result: unknown): void {
    if (!result) {
      return;
    }

    let successCount = 0;
    let errorCount = 0;

    // Kiểm MẢNG trước: `typeof [] === 'object'` nên để nhánh object đứng trước thì mảng dòng đã nhập
    // (1 trong 2 dạng importExcel trả về) bị đọc thành successCount = 0 ⇒ không có toast thành công.
    if (Array.isArray(result)) {
      successCount = result.length;
    } else if (typeof result === 'object' && result !== null) {
      const res = result as Partial<GoodsCategoryImportResultDto>;
      successCount = res.successCount ?? 0;
      errorCount = res.errorCount ?? 0;
    } else if (typeof result === 'number') {
      successCount = result;
    }

    if (successCount > 0) {
      const msg = this.translate.instant('goodsCategory.message.importSuccessWithCount', { count: successCount });
      this.toastService.success(msg);
      if (errorCount > 0) {
        this.toastService.warn(this.translate.instant('goodsCategory.message.importHasErrors', { errorCount }));
      }
      this.store.setCurrentPage(1);
      this.loadGoodsClassOptions();
      this.fetchList();
    } else if (errorCount > 0) {
      this.toastService.error(this.translate.instant('goodsCategory.message.importFailedAll', { errorCount }));
    }
  }

  /**
   * Xuất Excel — DTNN_2026_PM-132.
   *
   * Bỏ toast "đang xuất": chính nó là cái bị lặp vô hạn khi người dùng bấm × để tắt.
   * Thay bằng overlay chặn thao tác trong lúc tải, vừa cho biết hệ thống đang chạy
   * vừa không cho bấm Xuất chồng lần thứ hai.
   */
  exportExcel(): void {
    if (this.exporting()) {
      return;
    }
    this.exporting.set(true);
    this.service
      .exportExcel({
        ...this.currentCriteria,
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      // finalize chạy ở mọi đường ra (xong, lỗi, huỷ) — không để overlay treo.
      .pipe(finalize(() => this.exporting.set(false)))
      .subscribe({
        next: (blob) => {
          const today = new Date().toISOString().slice(0, 10);
          saveAs(blob, `loai-hang-hoa-${today}.xlsx`);
          this.toastService.success(this.translate.instant('goodsCategory.message.exportSuccess'));
        },
        error: (err) => {
          this.showError(err, 'goodsCategory.message.exportFailed');
        },
      });
  }

  confirmDelete(row: GoodsCategoryDto): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id!),
      successKey: 'goodsCategory.message.deleteSuccess',
      onDone: () => {
        this.loadGoodsClassOptions();
        this.fetchList();
      },
    });
  }

  showError(err: unknown, fallbackKey: string): void {
    const body = (err as { error?: { error?: string; message?: string; detail?: string } })?.error;
    const detail = body?.detail || body?.error || body?.message || '';
    this.toastService.error(this.translate.instant(fallbackKey), detail, { sticky: true });
  }

  fetchList(): void {
    this.slowResponse.set(false);
    this.store.setLoading(true);
    const params: GoodsCategorySearchParams = {
      ...this.currentCriteria,
      page: this.store.getCurrentPage(),
      pageSize: this.store.getPageSize(),
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    };
    this.service
      .search(params)
      .pipe(timeout(10000))
      .subscribe({
        next: (res) => {
          this.store.setList(res.content || [], res.totalElements);
          this.store.setLoading(false);
        },
        error: (err) => {
          this.store.setLoading(false);
          this.slowResponse.set(true);
          const msg = this.translate.instant('common.slowResponseOrTimeout');
          this.toastService.error(msg, '', { sticky: true });
        },
      });
  }
}
