import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { saveBlobResponse } from '../shared/services/file-download.util';
import { EXPORT_HISTORY_DEFAULT_SORT, EXPORT_JOB_STATUS } from './constants/export-history.const';
import { ExportHistorySearchCriteria, ReportExportHistory } from './dto/export-history.dto';
import { ExportHistoryService } from './services/export-history.service';
import { ExportHistoryStore } from './store/export-history.store';

@Injectable()
export class ExportHistoryFacade extends FacadeRegistry {
  private readonly service = inject(ExportHistoryService);
  private readonly store = inject(ExportHistoryStore);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);

  private currentCriteria: ExportHistorySearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly downloadingId = this.store.getDownloadingId;

  init(): void {
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: ExportHistorySearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(EXPORT_HISTORY_DEFAULT_SORT.sortField, EXPORT_HISTORY_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /** Người dùng bấm "Làm mới" để xem job nền đã chạy xong chưa. */
  refresh(): void {
    this.fetchList();
  }

  /** Chỉ job đã hoàn tất mới có file để tải. */
  canDownload(row: ReportExportHistory): boolean {
    return row.status === EXPORT_JOB_STATUS.DONE && !!row.objectKey;
  }

  download(row: ReportExportHistory): void {
    if (!this.canDownload(row)) {
      return;
    }
    this.store.setDownloadingId(row.reportExportHistoryId);
    this.service.download(row.reportExportHistoryId).subscribe({
      next: (response) => {
        this.store.setDownloadingId(null);
        saveBlobResponse(response, row.fileName || `${row.reportCode}.${row.docType}`);
      },
      error: () => {
        this.store.setDownloadingId(null);
        this.toastService.error(this.translate.instant('exportHistory.message.downloadFailed'));
      },
    });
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
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: () => this.store.setLoading(false),
      });
  }
}
