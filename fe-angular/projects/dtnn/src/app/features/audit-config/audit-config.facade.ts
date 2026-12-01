import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { AuditConfigFormDialogComponent } from './components/audit-config-form-dialog/audit-config-form-dialog.component';
import { AUDIT_CONFIG_DEFAULT_SORT, AUDIT_CONFIG_FLAG } from './constants/audit-config.const';
import type { AuditConfig, AuditConfigDialogMode, AuditConfigPageResponse, AuditConfigSearchCriteria } from './dto/audit-config.dto';
import { AuditConfigService } from './services/audit-config.service';
import { AuditConfigStore } from './store/audit-config.store';

/**
 * Điều phối màn cấu hình bật/tắt audit theo bảng (S11). Component CHỈ được gọi facade (Rule §3).
 * @param service Service audit config.
 * @param store Store audit config.
 * @param dialogService Dialog service.
 * @param feedback Feedback service.
 */
@Injectable()
export class AuditConfigFacade extends FacadeRegistry {
  private readonly service = inject(AuditConfigService);
  private readonly store = inject(AuditConfigStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: AuditConfigSearchCriteria = {};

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

  search(criteria: AuditConfigSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    this.store.setCurrentPage(1);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(1);
    this.store.setSort(AUDIT_CONFIG_DEFAULT_SORT.sortField, AUDIT_CONFIG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    this.store.setCurrentPage(state.currentPage ?? 1);
    if (state.recordPerPage) {
      this.store.setPageSize(state.recordPerPage);
    }
    this.fetchList();
  }

  openFormDialog(mode: AuditConfigDialogMode, editData?: AuditConfig): void {
    this.dialogService
      .openDialog(AuditConfigFormDialogComponent, { mode, editData }, { width: '640px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey = mode === 'EDIT' ? 'auditConfig.message.updateSuccess' : 'auditConfig.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        this.fetchList();
      });
  }

  /**
   * Xoá HẲN (Rule §11.13 không áp — bảng này không có cột trạng thái để xoá mềm), nên dùng
   * `confirmHardDelete` (câu chữ nói đúng: mất vĩnh viễn), KHÔNG dùng `confirmSoftDelete`.
   */
  confirmDelete(row: AuditConfig): void {
    this.feedback.confirmHardDelete({
      delete$: () => this.service.delete(row.id),
      successKey: 'auditConfig.message.deleteSuccess',
      onDone: () => this.fetchList(),
    });
  }

  /** Bật/tắt nhanh công tắc tổng ngay trên dòng — gọi endpoint riêng, không qua form.
   * Tối ưu: chỉ cập nhật row đó trong store, KHÔNG fetch lại toàn bộ danh sách.
   * Dùng loading riêng cho row thay vì lock toàn trang. */
  toggleEnabled(row: AuditConfig): void {
    this.store.setRowLoading(row.id, true);
    this.service.toggleEnabled(row.id).subscribe({
      next: (updatedRow: AuditConfig) => {
        this.feedback.showSuccess('auditConfig.message.toggleSuccess');
        this.store.updateRow({ ...updatedRow, _loading: false });
      },
      error: () => this.store.setRowLoading(row.id, false),
    });
  }

  refreshCache(): void {
    this.store.setLoading(true);
    this.service.refreshCache().subscribe({
      next: () => {
        this.feedback.showSuccess('auditConfig.message.refreshCacheSuccess');
        this.store.setLoading(false);
      },
      error: () => this.store.setLoading(false),
    });
  }

  /**
   * Bật audit cho TẤT CẢ dòng trên trang hiện tại (opt-in).
   * Bật cờ `enabled` + 3 cờ log → 'Y'.
   * Tối ưu: gọi 1 API batch duy nhất thay vì N requests riêng lẻ.
   */
  bulkEnableAll(): void {
    const rows = this.store.getList();
    if (!rows.length) {
      this.feedback.showLocalError('auditConfig.message.noRecords');
      return;
    }
    const rowsToUpdate = rows.filter((r) => !this.isAllEnabled(r));
    if (!rowsToUpdate.length) {
      this.feedback.showSuccess('auditConfig.message.allAlreadyEnabled');
      return;
    }
    this.feedback.confirm({
      titleKey: 'auditConfig.action.bulkEnableAll',
      descriptionKey: 'auditConfig.message.bulkEnableConfirm',
      onConfirm: () => {
        this.store.setLoading(true);
        const ids = rowsToUpdate.map((r) => r.id);
        this.service.bulkUpdate(ids, true).subscribe({
          next: (updatedRows: AuditConfig[]) => {
            this.feedback.showSuccess('auditConfig.message.bulkEnableSuccess');
            updatedRows.forEach((row) => {
              this.store.updateRow(row);
            });
            this.store.setLoading(false);
          },
          error: () => this.store.setLoading(false),
        });
      },
    });
  }

  /**
   * Tắt audit cho TẤT CẢ dòng trên trang hiện tại.
   * Tắt cờ `enabled` → 'N' (giữ nguyên 3 cờ log vì chúng chỉ có nghĩa khi `enabled='Y'`).
   * Tối ưu: gọi 1 API batch duy nhất thay vì N requests riêng lẻ.
   */
  bulkDisableAll(): void {
    const rows = this.store.getList();
    if (!rows.length) {
      this.feedback.showLocalError('auditConfig.message.noRecords');
      return;
    }
    const rowsToUpdate = rows.filter((r) => r.enabled !== AUDIT_CONFIG_FLAG.NO);
    if (!rowsToUpdate.length) {
      this.feedback.showSuccess('auditConfig.message.allAlreadyDisabled');
      return;
    }
    this.feedback.confirm({
      titleKey: 'auditConfig.action.bulkDisableAll',
      descriptionKey: 'auditConfig.message.bulkDisableConfirm',
      onConfirm: () => {
        this.store.setLoading(true);
        const ids = rowsToUpdate.map((r) => r.id);
        this.service.bulkUpdate(ids, false).subscribe({
          next: (updatedRows: AuditConfig[]) => {
            this.feedback.showSuccess('auditConfig.message.bulkDisableSuccess');
            // Cập nhật từng row trong store thay vì fetch lại
            updatedRows.forEach((row) => {
              this.store.updateRow(row);
            });
            this.store.setLoading(false);
          },
          error: () => this.store.setLoading(false),
        });
      },
    });
  }

  private isAllEnabled(row: AuditConfig): boolean {
    return (
      row.enabled === AUDIT_CONFIG_FLAG.YES &&
      row.logInsert === AUDIT_CONFIG_FLAG.YES &&
      row.logUpdate === AUDIT_CONFIG_FLAG.YES &&
      row.logDelete === AUDIT_CONFIG_FLAG.YES
    );
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // store đã 1-based khớp cdtnn-paginator, BE cũng nhận page 1-based nên gửi thẳng.
        page: this.store.getCurrentPage(),
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res: AuditConfigPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }
}
