import { inject, Injectable } from '@angular/core';
import {
  CDTNNPaginatorState,
  CommonDialogService,
  DIALOG_ICON_ENUM,
  DialogConfirmComponent,
  ToastService,
} from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { TranslateService } from '@ngx-translate/core';
import type { DynamicDialogRef } from 'primeng/dynamicdialog';
import { AuditClientAppFormDialogComponent } from './components/audit-client-app-form-dialog/audit-client-app-form-dialog.component';
import type {
  AuditClientApp,
  AuditClientAppDialogMode,
  AuditClientAppDialogResult,
  AuditClientAppPageResponse,
  AuditClientAppSearchCriteria,
} from './dto/audit-client-app.dto';
import { AuditClientAppService } from './services/audit-client-app.service';
import { AuditClientAppStore } from './store/audit-client-app.store';

/** Điều phối màn "Ứng dụng ghi log". Component CHỈ được gọi facade (Rule §3). */
@Injectable()
export class AuditClientAppFacade extends FacadeRegistry {
  private readonly service = inject(AuditClientAppService);
  private readonly store = inject(AuditClientAppStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);
  private readonly toast = inject(ToastService);
  private readonly translate = inject(TranslateService);

  private currentCriteria: AuditClientAppSearchCriteria = {};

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

  search(criteria: AuditClientAppSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    // Đổi điều kiện lọc -> về trang 1 (Rule §11.5).
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  reset(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    // `currentPage` của paginator là 1-based, store giữ 0-based.
    this.store.setCurrentPage(Math.max(0, (state.currentPage ?? 1) - 1));
    this.store.setPageSize(state.recordPerPage);
    this.fetchList();
  }

  changeSort(event: { field?: string; order?: number }): void {
    if (!event.field) {
      return;
    }
    this.store.setSort(event.field, event.order === -1 ? 'DESC' : 'ASC');
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  openFormDialog(mode: AuditClientAppDialogMode, editData?: AuditClientApp): void {
    this.dialogService
      .openDialog(AuditClientAppFormDialogComponent, { mode, editData }, { width: '640px' })
      .subscribe((value) => {
        const result = value as AuditClientAppDialogResult | null;
        if (!result) {
          return;
        }
        if (result.deleteRequested) {
          if (editData) {
            this.confirmDelete(editData);
          }
          return;
        }
        // Bám `savedMode` (mode lúc bấm Lưu), không bám `mode` lúc mở.
        this.feedback.showSuccess(
          result.savedMode === 'edit' ? 'auditClientApp.message.updateSuccess' : 'auditClientApp.message.createSuccess',
        );
        this.fetchList();
      });
  }

  /**
   * Xoá **mềm** (backend đặt `STATUS=0`). Không dùng `CrudFeedbackService.confirmSoftDelete` vì nó toast theo
   * KHOÁ i18n, còn màn này phải hiện đúng câu backend trả (FPT bị chặn, v.v.).
   */
  confirmDelete(row: AuditClientApp): void {
    this.dialogService
      .openDialog(
        DialogConfirmComponent,
        {
          title: 'common.deleteTitle',
          // `description` render bằng innerHTML nên xuống dòng bằng <br> (xem template của lib).
          description: this.translate.instant('common.deleteConfirm', {
            status: this.translate.instant('auditClientApp.status.inactive'),
          }),
          iconType: DIALOG_ICON_ENUM.DELETE,
          btnCancelLabel: 'common.back',
          btnConfirmLabel: 'common.confirm',
          submitHandler: (dialogRef: DynamicDialogRef) => {
            this.service.delete(row.id).subscribe({
              next: (message: string): void => {
                dialogRef.close(true);
                this.toast.success(message || this.translate.instant('auditClientApp.message.deleteSuccess'));
                this.fetchList();
              },
              // Lỗi HTTP (kể cả luật chặn FPT) đã có toast từ AppInterceptor -> không toast lại.
              error: (): void => dialogRef.close(false),
            });
          },
          closeHandler: (dialogRef: DynamicDialogRef) => dialogRef.close(false),
        },
      )
      .subscribe();
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // Backend nhận page 1-based, store giữ 0-based cho paginator.
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res: AuditClientAppPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }
}
