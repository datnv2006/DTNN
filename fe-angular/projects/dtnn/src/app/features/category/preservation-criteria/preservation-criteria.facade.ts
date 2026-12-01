import { inject, Injectable } from '@angular/core';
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
import { saveBlobResponse } from '../../report-config/shared/services/file-download.util';
import { PreservationCriteriaFormDialogComponent } from './components/preservation-criteria-form/preservation-criteria-form-dialog.component';
import { PRESERVATION_CRITERIA_DEFAULT_SORT } from './constants/preservation-criteria.const';
import { PreservationCriteria, PreservationCriteriaDialogMode, PreservationCriteriaDialogResult, PreservationCriteriaSearchCriteria } from './dto/preservation-criteria.dto';
import { PreservationCriteriaService } from './services/preservation-criteria.service';
import { PreservationCriteriaStore } from './store/preservation-criteria.store';

@Injectable()
export class PreservationCriteriaFacade extends FacadeRegistry {
  private readonly service = inject(PreservationCriteriaService);
  private readonly store = inject(PreservationCriteriaStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: PreservationCriteriaSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  init(): void {
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: PreservationCriteriaSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  /** Làm mới = bỏ điều kiện lọc nâng cao; `keep` (vd từ khoá ô tìm nhanh) được giữ lại — chi_tieu_so_bq.md. */
  resetFilter(keep: PreservationCriteriaSearchCriteria = {}): void {
    this.currentCriteria = keep;
    this.store.setCurrentPage(0);
    this.store.setSort(PRESERVATION_CRITERIA_DEFAULT_SORT.sortField, PRESERVATION_CRITERIA_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    // CDTNNPaginatorState.currentPage là 1-based (trang 1 = 1, trang 2 = 2)
    // Store dùng 0-based (trang 1 = 0, trang 2 = 1)
    this.store.setCurrentPage((event.currentPage ?? 1) - 1);
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  openFormDialog(mode: PreservationCriteriaDialogMode, editData?: PreservationCriteria): void {
    this.dialogService
      .openDialog(PreservationCriteriaFormDialogComponent, { mode, editData }, { width: '720px' })
      .subscribe((value) => {
        const result = value as PreservationCriteriaDialogResult | null;
        if (!result) {
          return;
        }
        const messageKey =
          result.savedMode === 'edit' ? 'preservationCriteria.message.updateSuccess' : 'preservationCriteria.message.createSuccess';
        this.toastService.success(this.translate.instant(messageKey), this.translate.instant(messageKey + 'Detail'));
        // Sau khi Lưu (thêm mới hoặc sửa) danh sách về trang 1 — chi_tieu_so_bq.md, prototype. Thêm mới nằm dòng đầu
        // (mới nhất trước); sửa không đổi vị trí vì sắp theo thời điểm tạo.
        this.store.setCurrentPage(0);
        this.fetchList();
      });
  }

  openImportDialog(): void {
    import('./components/preservation-criteria-import-dialog/preservation-criteria-import-dialog.component')
      .then((m) => m.PreservationCriteriaImportDialogComponent)
      .then((component) => {
        this.dialogService.openDialog(component, {}, { width: '600px' }).subscribe((result) => {
          if (result === true) {
            // Import thành công, refresh list
            this.fetchList();
          }
        });
      });
  }

  exportToExcel(): void {
    this.store.setLoading(true);
    this.service.exportToExcel({
      ...this.currentCriteria,
      page: 1,
      pageSize: 9999, // Export tất cả dữ liệu match filter
      sortField: this.store.getSortField(),
      sortDirection: this.store.getSortDirection(),
    }).subscribe({
      next: (response) => {
        this.store.setLoading(false);
        saveBlobResponse(response, 'Danh-muc-cong-viec-bao-quan.xlsx');
        this.toastService.success(this.translate.instant('preservationCriteria.message.exportSuccess'));
      },
      error: (err) => {
        this.store.setLoading(false);
        this.showError(err, 'preservationCriteria.export.failed');
      },
    });
  }

  confirmDelete(row: PreservationCriteria): void {
    const description = this.translate.instant('preservationCriteria.message.deleteConfirm', { name: row.maChiTieu });
    this.dialogService
      .openDialog(DialogConfirmComponent, {
        title: this.translate.instant('preservationCriteria.message.deleteTitle'),
        description,
        iconType: DIALOG_ICON_ENUM.DELETE,
        btnCancelLabel: 'common.cancel',
        btnConfirmLabel: 'common.delete',
        submitHandler: (dialogRef: DynamicDialogRef) => {
          this.service.delete(row.id).subscribe({
            next: () => {
              dialogRef.close(true);
              this.toastService.success(this.translate.instant('preservationCriteria.message.deleteSuccess'), this.translate.instant('preservationCriteria.message.deleteSuccessDetail'));
              this.fetchList();
            },
            error: (err) => this.showError(err, 'common.deleteFailed'),
          });
        },
        closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
      })
      .subscribe();
  }

  private showError(err: unknown, fallbackKey: string): void {
    const body = (err as { error?: { error?: string; message?: string } })?.error;
    const detail = body?.error || body?.message || '';
    this.toastService.error(this.translate.instant(fallbackKey), detail, { sticky: true });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        page: this.store.getCurrentPage() + 1,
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
}
