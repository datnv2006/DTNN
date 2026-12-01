import { DestroyRef, inject, Injectable } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { CDTNNPaginatorState, CommonDialogService, ToastService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { TranslateService } from '@ngx-translate/core';
import { ExportFormat } from '../shared/constants/report-shared.const';
import { openBlobInNewTab, saveBlobResponse } from '../shared/services/file-download.util';
import { ReportConfigService } from '../report-management/services/report-config.service';
import { ReportParameter } from '../report-management/dto/report-parameter.dto';
import { OfflineExportDialogComponent } from './components/offline-export-dialog/offline-export-dialog.component';
import type { ReportInstance } from './dto/report-viewer.dto';
import { ReportViewerService } from './services/report-viewer.service';
import { ReportViewerStore } from './store/report-viewer.store';
import { CurrentUserService } from '@core/services/current-user.service';
import { catchError, combineLatest, map, Observable, of, shareReplay, Subject, switchMap } from 'rxjs';
import { ApDomainService } from '../../category/ap-domain/services/ap-domain.service';
import { formatPeriodTime } from './utils/report-instance-text';
import { reportViewPolicy, parameterListText } from './utils/report-parameter-rules';
import { performerColumnValues } from './utils/report-instance-performer';

/** Kết quả dialog nhập ghi chú trước khi đẩy hàng đợi xuất nền. */
interface OfflineDialogResult {
  note: string;
}

@Injectable()
export class ReportViewerFacade extends FacadeRegistry {
  private readonly service = inject(ReportViewerService);
  private readonly reportConfigService = inject(ReportConfigService);
  private readonly store = inject(ReportViewerStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly translate = inject(TranslateService);
  private readonly toastService = inject(ToastService);
  readonly currentUserService = inject(CurrentUserService);
  private readonly apDomainService = inject(ApDomainService);
  /** Tên kỳ báo cáo theo mã (AP_DOMAIN `REPPERIOD`: N → Năm…) — nạp 1 lần; lỗi ⇒ rỗng, cột hiện mã. */
  private readonly periodNames$: Observable<Record<string, string>> = this.apDomainService
    .getByTypeActive('REPPERIOD')
    .pipe(
      map((rows) => Object.fromEntries((rows ?? []).map((r) => [String(r.code).toUpperCase(), r.name]))),
      catchError(() => of({})),
      shareReplay(1),
    );

  /**
   * Mở bản từ link thông báo. `switchMap` để bấm 2 thông báo liên tiếp chỉ còn kết quả của lần SAU, và
   * `takeUntilDestroyed` để phản hồi muộn sau khi rời màn không còn mở popup.
   */
  private readonly instanceRequest$ = new Subject<{ id: number; onFound: (row: ReportInstance) => void }>();

  readonly catalog = this.store.getFilteredCatalog;
  readonly selectedCode = this.store.getSelectedCode;
  readonly form = this.store.getForm;
  readonly loadingForm = this.store.getLoadingForm;
  readonly paramOptions = this.store.getParamOptions;
  readonly previewUrl = this.store.getPreviewUrl;
  readonly exporting = this.store.getExporting;
  readonly instances = this.store.getInstances;
  readonly instancesTotal = this.store.getInstancesTotal;
  readonly loadingInstances = this.store.getLoadingInstances;
  readonly instancesPage = this.store.getInstancesPage;
  readonly instancesPageSize = this.store.getInstancesPageSize;

  private instancesRequestId = 0;
  private instancePeriodLabel = '';
  private instanceFilters: Record<string, unknown> = {};

  constructor() {
    super();
    this.instanceRequest$
      .pipe(
        switchMap(({ id, onFound }) =>
          this.service.getInstance(id).pipe(
            map((row) => ({ row, onFound })),
            catchError(() => of({ row: null, onFound })),
          ),
        ),
        takeUntilDestroyed(inject(DestroyRef)),
      )
      .subscribe(({ row, onFound }) => {
        if (row?.reportInstanceId) {
          onFound(row);
        } else {
          this.toastService.warn(this.translate.instant('reportViewer.message.instanceNotFound'));
        }
      });
  }

  init(): void {
    this.currentUserService.load().subscribe({ error: () => this.currentUserService.user.set(null) });
    this.loadCatalog();
  }

  destroy(): void {
    this.store.reset();
  }

  filterCatalog(keyword: string): void {
    this.store.setCatalogKeyword(keyword);
  }

  changeInstancesPage(event: CDTNNPaginatorState): void {
    this.store.setInstancesPage(Math.max(0, (event.currentPage ?? 1) - 1));
    this.store.setInstancesPageSize(event.recordPerPage);
    const reportConfigId = this.store.getForm()?.reportConfigId;
    if (reportConfigId) {
      this.fetchInstances(reportConfigId, this.instancePeriodLabel);
    }
  }

  searchInstances(periodLabel: string, filters: Record<string, unknown> = {}): void {
    const reportConfigId = this.store.getForm()?.reportConfigId;
    if (!reportConfigId) {
      return;
    }
    this.instancePeriodLabel = periodLabel;
    this.instanceFilters = filters;
    this.store.setInstancesPage(0);
    this.fetchInstances(reportConfigId, this.instancePeriodLabel);
  }

  refreshInstances(): void {
    const reportConfigId = this.store.getForm()?.reportConfigId;
    if (reportConfigId) {
      this.fetchInstances(reportConfigId, this.instancePeriodLabel);
    }
  }

  /** Chọn báo cáo -> nạp định nghĩa form tham số. */
  selectReport(code: string): void {
    if (this.store.getSelectedCode() === code) {
      return;
    }
    this.store.setSelectedCode(code);
    this.store.setForm(null);
    this.store.clearParamOptions();
    this.store.setPreviewUrl(null);
    this.instancePeriodLabel = '';
    this.instanceFilters = {};
    this.instancesRequestId++;
    this.store.resetInstances();
    this.store.setLoadingForm(true);

    this.service.getForm(code).subscribe({
      next: (form) => {
        if (this.store.getSelectedCode() !== code) {
          return;
        }
        this.store.setForm(form);
        this.store.setLoadingForm(false);
        this.loadInitialOptions(code, form.params ?? {} as never);
        if (!reportViewPolicy(form.params).viewOnly) { this.loadInstances(form.reportConfigId); }
      },
      error: () => {
        if (this.store.getSelectedCode() !== code) {
          return;
        }
        this.store.setLoadingForm(false);
        // Mã sai hoặc không được cấp quyền (BE chặn ở `/report-export/{code}/params`): trả về trạng
        // thái CHƯA CHỌN, không để treo một báo cáo đang chọn mà mãi không có form. Xoá luôn
        // `selectedCode` để người dùng bấm lại đúng mã đó còn gọi được (hàm này chặn chọn trùng).
        this.store.setSelectedCode(null);
        this.toastService.error(this.translate.instant('reportViewer.message.loadFormFailed'));
      },
    });
  }

  /**
   * Nạp lại option của một tham số dạng chọn.
   *
   * Gọi khi mở màn (nạp lần đầu) và khi giá trị tham số cha thay đổi — nguồn API có thể nhận
   * tham số đầu vào lấy từ chính form đang nhập.
   */
  refreshParamOptions(paramCode: string, currentValues: Record<string, unknown>): void {
    const code = this.store.getSelectedCode();
    if (!code) {
      return;
    }
    this.service.refreshBy(code, paramCode, currentValues).subscribe({
      next: (rows) => this.store.setParamOptions(paramCode, rows ?? []),
      error: () => this.store.setParamOptions(paramCode, []),
    });
  }

  /** Xem trước PDF ngay trên màn hình. */
  viewOnline(params: Record<string, unknown>, onReady?: () => void): void {
    const code = this.store.getSelectedCode();
    if (!code) {
      return;
    }
    this.store.setExporting(true);
    this.service.viewOnline(code, params).subscribe({
      next: (response) => {
        this.store.setExporting(false);
        const url = openBlobInNewTab(response);
        this.store.setPreviewUrl(url);
        if (url) {
          onReady?.();
        }
      },
      error: () => {
        this.store.setExporting(false);
        this.toastService.error(this.translate.instant('reportViewer.message.viewFailed'));
      },
    });
  }

  /** Nạp một bản đã lập theo id (mở từ link thông báo). Không có / lỗi ⇒ toast cảnh báo, không gọi `onFound`. */
  loadInstance(id: number, onFound: (row: ReportInstance) => void): void {
    this.instanceRequest$.next({ id, onFound });
  }

  clearPreview(): void {
    this.store.setPreviewUrl(null);
  }

  /** Xuất trực tiếp, tải file về máy. */
  exportFile(format: ExportFormat, params: Record<string, unknown>): void {
    const code = this.store.getSelectedCode();
    if (!code) {
      return;
    }
    this.store.setExporting(true);
    this.service.exportFile(code, format, params).subscribe({
      next: (response) => {
        this.store.setExporting(false);
        saveBlobResponse(response, `${code}.${format}`);
      },
      error: () => {
        this.store.setExporting(false);
        this.toastService.error(this.translate.instant('reportViewer.message.exportFailed'));
      },
    });
  }

  exportInstance(row: ReportInstance, format: ExportFormat): void {
    this.store.setExporting(true);
    this.service.exportInstance(row.reportInstanceId, format).subscribe({
      next: (response) => { this.store.setExporting(false); saveBlobResponse(response, `bao-cao-${row.reportInstanceId}.${format}`); },
      error: () => { this.store.setExporting(false); this.toastService.error(this.translate.instant('reportViewer.message.exportFailed')); },
    });
  }

  /** Đẩy vào hàng đợi xuất nền — hỏi ghi chú trước, kết quả xem ở màn Lịch sử báo cáo. */
  exportOffline(format: ExportFormat, params: Record<string, unknown>): void {
    const code = this.store.getSelectedCode();
    if (!code) {
      return;
    }
    this.dialogService
      .openDialog(OfflineExportDialogComponent, { format }, { width: '560px' })
      .subscribe((result) => {
        const dialogResult = result as OfflineDialogResult | null;
        if (!dialogResult) {
          return;
        }
        this.service.enqueueOffline(code, format, { params, note: dialogResult.note }).subscribe({
          next: () => this.toastService.success(this.translate.instant('reportViewer.message.offlineQueued')),
          error: (err) => {
            const body = (err as { error?: { error?: string; message?: string } })?.error;
            this.toastService.error(
              body?.error || body?.message || this.translate.instant('reportViewer.message.offlineFailed'),
            );
          },
        });
      });
  }

  private loadCatalog(): void {
    this.reportConfigService.getOptions().subscribe({
      next: (rows) =>
        this.store.setCatalog(
          rows.map((row) => ({ reportConfigId: row.id, code: row.code, name: row.name })),
        ),
      error: () => this.toastService.error(this.translate.instant('reportViewer.message.loadCatalogFailed')),
    });
  }

  private loadInstances(reportConfigId: number): void {
    this.store.setInstancesPage(0);
    this.fetchInstances(reportConfigId);
  }

  private fetchInstances(reportConfigId: number, periodLabel = ''): void {
    const requestId = ++this.instancesRequestId;
    this.store.setLoadingInstances(true);
    const search$ = this.service.searchInstances(
      reportConfigId,
      this.store.getInstancesPage() + 1,
      this.store.getInstancesPageSize(),
      periodLabel,
      this.instanceFilters,
    );
    combineLatest([search$, this.periodNames$])
      .subscribe({
        next: ([response, periodNames]) => {
          if (requestId !== this.instancesRequestId) {
            return;
          }
          const performerColumns = !!reportViewPolicy(this.store.getForm()?.params ?? []).performerColumns;
          const rows = (response.content ?? []).map((row) => ({
            ...row,
            ...Object.fromEntries((this.store.getForm()?.params ?? []).filter((p) => p.listColOrder != null).map((p) => [
              p.hiddenName,
              parameterListText(p, row.params ?? {}),
            ])),
            reportCode: row.reportCode || '_',
            orgName: row.orgName || (row.orgId != null ? `ID: ${row.orgId}` : '-'),
            periodLabel: row.periodType ? (periodNames[row.periodType.toUpperCase()] ?? row.periodType) : '-',
            timeLabel: formatPeriodTime(row.periodType, row.time),
            createdAt: row.createdAt || '-',
            createdUserName: row.createdUserName || row.createdBy || '-',
            createdUserPosition: row.createdUserPosition || '-',
            // Báo cáo bật performerColumns: cột theo Bảng T2 (người tác động cuối, mã - tên đơn vị, lý do).
            ...(performerColumns ? performerColumnValues(row) : {}),
          }));
          this.store.setInstances(rows, response.totalElements ?? 0);
          this.store.setLoadingInstances(false);
        },
        error: () => {
          if (requestId !== this.instancesRequestId) {
            return;
          }
          this.store.setInstances([], 0);
          this.store.setLoadingInstances(false);
          this.toastService.error(this.translate.instant('reportViewer.message.loadInstancesFailed'));
        },
      });
  }

  /** Nạp option lần đầu cho mọi tham số có gắn nguồn API. */
  private loadInitialOptions(code: string, params: ReportParameter[]): void {
    (params ?? [])
      .filter((param) => !!param.reportApiId)
      .forEach((param) => {
        this.service.refreshBy(code, param.hiddenName, {}).subscribe({
          next: (rows) => this.store.setParamOptions(param.hiddenName, rows ?? []),
          error: () => this.store.setParamOptions(param.hiddenName, []),
        });
      });
  }
}
