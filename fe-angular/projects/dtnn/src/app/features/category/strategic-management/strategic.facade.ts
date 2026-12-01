import { inject, Injectable } from "@angular/core";
import { FacadeRegistry } from "@core/base/facade-registry";
import { Strategic, StrategicDialogMode, StrategicDialogResult, StrategicSearchCriteria, StrategicSearchParams } from "./dto/strategic.dto";
import { CrudFeedbackService } from "../../../core/services/crud-feedback.service";
import { StrategicService } from "./services/strategic.service";
import { CDTNNPaginatorState, CommonDialogService, ToastService } from "@cdtnn-core/ui";
import { StrategicStore } from "./store/strategic.store";
import { AP_DOMAIN_COMMON_STATUS_TYPE } from "../ap-domain/constants/ap-domain.const";
import { ApDomainService } from "../ap-domain/services/ap-domain.service";
import { STRATEGIC_DEFAULT_SORT } from "./constants/strategic.const";
import { StrategicFormDialogComponent } from "./components/strategic-form-dialog.component";
import { StrategicImportDialogComponent } from "./components/strategic-import-dialog/strategic-import-dialog.component";
import { TranslateService } from "@ngx-translate/core";

@Injectable()
export class StrategicFacade extends FacadeRegistry {
  private readonly service = inject(StrategicService);
  private readonly serviceApdomain = inject(ApDomainService);
  private readonly store = inject(StrategicStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: StrategicSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly statusOptions = this.store.getStatusOptions;

  init(): void {
    this.loadStatusOptions();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  loadStatusOptions(): void {
    this.serviceApdomain.getByTypeActive(AP_DOMAIN_COMMON_STATUS_TYPE).subscribe({
      next: (rows) =>
        this.store.setStatusOptions(rows.map((row) => ({ value: Number(row.value ?? row.code), label: row.name }))),
    });
  }

  search(criteria: StrategicSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(1);
    this.store.setSort(STRATEGIC_DEFAULT_SORT.sortField, STRATEGIC_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(event.currentPage);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /**
   * Mở popup thêm / sửa / xem / nhân bản.
   *
   * Danh mục mở bằng **popup**, không phải trang riêng (Rule §11.10 — nhóm "các màn danh mục còn
   * lại"). Chế độ `view` chỉ đọc nên không cần làm mới danh sách khi đóng.
   */
  openFormDialog(mode: StrategicDialogMode, editData?: Strategic): void {
    this.dialogService
      .openDialog(StrategicFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((value) => {
        // `openDialog` trả Observable<unknown> -> thu hẹp kiểu ở đây, không ép ở chữ ký callback.
        const result = value as StrategicDialogResult | null;
        if (!result) {
          return;
        }
        // Chế độ Xem bấm "Xóa": popup tự đóng, hộp xác nhận mở ở đây (một nguồn câu chữ duy nhất).
        if (result.deleteRequested) {
          if (editData) {
            this.confirmDelete(editData);
          }
          return;
        }
        // Bám `savedMode` chứ KHÔNG bám `mode`: mở ở Xem rồi bấm Sửa thì `mode` vẫn là 'view',
        // dùng nó sẽ báo "Thêm mới thành công" cho một lượt cập nhật.
        const messageKey =
          result.savedMode === 'edit' ? 'strategic.message.updateSuccess' : 'strategic.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        this.fetchList();
      });
  }

  /**
   * Xoá **mềm** (Rule §11.13) — câu chữ hộp xác nhận lấy từ `CrudFeedbackService`, không tự chế
   * riêng cho màn này (§11.7).
   */
  confirmDelete(row: Strategic): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.strategicId),
      successKey: 'strategic.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage(),
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res) => {
          this.store.setList(res.content, res.totalElements);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }

  openImportDialog(): void {
    this.dialogService.openDialog(StrategicImportDialogComponent, {}, { width: '640px' }).subscribe((result) => {
      if (result) {
        this.fetchList();
      }
    });
  }

  exportExcel(): void {
      const params: StrategicSearchParams = {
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
          link.download = `Quan_Ly_Chien_Luoc_${new Date().toISOString().slice(0, 10)}.xlsx`;
          link.click();
          window.URL.revokeObjectURL(url);
          this.toastService.success(this.translate.instant('strategic.message.exportSuccess'));
        },
        error: (err) => {
          this.toastService.error(err?.error?.message || this.translate.instant('strategic.message.exportError'));
        },
      });
    }
}