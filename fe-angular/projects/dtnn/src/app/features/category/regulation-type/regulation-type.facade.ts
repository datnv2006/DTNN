import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import { RegulationTypeFormDialogComponent } from './components/regulation-type-form/regulation-type-form-dialog.component';
import { REGULATION_TYPE_COMMON_STATUS_TYPE, REGULATION_TYPE_DEFAULT_SORT } from './constants/regulation-type.const';
import {
  RegulationType,
  RegulationTypeDialogMode,
  RegulationTypeDialogResult,
  RegulationTypeSearchCriteria,
} from './dto/regulation-type.dto';
import { RegulationTypeService } from './services/regulation-type.service';
import { RegulationTypeStore } from './store/regulation-type.store';
import { ApDomain } from '../ap-domain/dto/ap-domain.dto';

@Injectable()
export class RegulationTypeFacade extends FacadeRegistry {
  private readonly service = inject(RegulationTypeService);
  private readonly store = inject(RegulationTypeStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: RegulationTypeSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly statusOptions = this.store.getStatusOptions;

  init(): void {
    this.fetchList();
    this.loadStatusOptions();
  }

  destroy(): void {
    this.store.reset();
  }

  loadStatusOptions(): void {
    this.service.getByTypeActive(REGULATION_TYPE_COMMON_STATUS_TYPE).subscribe({
      next: (rows: ApDomain[]) =>
        this.store.setStatusOptions(
          rows.map((row) => ({
            value: Number(row.value ?? row.code),
            label: row.name,
          })),
        ),
    });
  }
  search(criteria: RegulationTypeSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(REGULATION_TYPE_DEFAULT_SORT.sortField, REGULATION_TYPE_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    const targetPage = Math.max(0, event.currentPage - 1);

    if (this.store.getPageSize() !== event.recordPerPage) {
      this.store.setPageSize(event.recordPerPage);
      this.store.setCurrentPage(0);
    } else {
      this.store.setCurrentPage(targetPage);
    }

    this.fetchList();
  }

  openFormDialog(mode: RegulationTypeDialogMode, editData?: RegulationType): void {
    this.dialogService
      .openDialog(RegulationTypeFormDialogComponent, { mode, editData }, { width: '800px' })
      .subscribe((value) => {
        const result = value as RegulationTypeDialogResult | null;
        if (!result) {
          return;
        }
        if (result.deleteRequested) {
          if (editData) {
            this.confirmDelete(editData);
          }
          return;
        }
        const messageKey =
          result.savedMode === 'edit' ? 'regulationType.message.updateSuccess' : 'regulationType.message.createSuccess';
        this.toastService.success(this.translate.instant(messageKey), this.translate.instant(messageKey + 'Detail'));
        this.fetchList();
      });
  }

  openImportDialog(): void {
    import('./components/regulation-type-import-dialog/regulation-type-import-dialog.component')
      .then((m) => m.RegulationTypeImportDialogComponent)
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
    this.service
      .exportToExcel({
        ...this.currentCriteria,
        page: 1,
        pageSize: 9999, // Export tất cả dữ liệu match filter
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (blob) => {
          this.store.setLoading(false);
          // Download file
          const url = window.URL.createObjectURL(blob);
          const link = document.createElement('a');
          link.href = url;
          const fileName = this.translate.instant('regulationType.title') || 'Danh sách QCVN - TCVN';
          link.download = `${fileName}.xlsx`;
          link.click();
          window.URL.revokeObjectURL(url);
          this.toastService.success(this.translate.instant('regulationType.message.exportSuccess'));
        },
        error: (err) => {
          this.store.setLoading(false);
          this.showError(err, 'regulationType.export.failed');
        },
      });
  }

  /**
   * Xoá **mềm** (Rule §11.13) — câu chữ hộp xác nhận lấy từ `CrudFeedbackService`, không tự chế
   * riêng cho màn này (§11.7).
   */
  confirmDelete(row: RegulationType): void {
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'regulationType.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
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
        error: (err) => {
          this.store.setLoading(false);
          this.showError(err, 'common.loadFailed');
        },
      });
  }
}
