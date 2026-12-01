import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { forkJoin } from 'rxjs';
import { ConnectionService } from '../connection/services/connection.service';
import { ReportGroupService } from '../report-group/services/report-group.service';
import { REPORT_STATUS } from '../shared/constants/report-shared.const';
import { ReportDialogMode } from '../shared/dto/report-shared.dto';
import { ParameterConfigDialogComponent } from './components/parameter-config-dialog/parameter-config-dialog.component';
import { ReportDesignerDialogComponent } from './components/report-designer-dialog/report-designer-dialog.component';
import { REPORT_CONFIG_DEFAULT_SORT } from './constants/report-management.const';
import { ReportConfig, ReportConfigSearchCriteria } from './dto/report-config.dto';
import { ReportConfigService } from './services/report-config.service';
import { ReportManagementStore } from './store/report-management.store';

@Injectable()
export class ReportManagementFacade extends FacadeRegistry {
  private readonly service = inject(ReportConfigService);
  private readonly groupService = inject(ReportGroupService);
  private readonly connectionService = inject(ConnectionService);
  private readonly store = inject(ReportManagementStore);
  private readonly dialogService = inject(CommonDialogService);
  /** Toast + hộp xác nhận dùng chung — câu chữ chuẩn component doc (Rule §11.7). */
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: ReportConfigSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  readonly groupOptions = this.store.getGroupOptions;
  readonly connectionOptions = this.store.getConnectionOptions;

  init(): void {
    this.loadDropdowns();
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  search(criteria: ReportConfigSearchCriteria): void {
    this.currentCriteria = criteria;
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  resetFilter(): void {
    this.currentCriteria = {};
    this.store.setCurrentPage(0);
    this.store.setSort(REPORT_CONFIG_DEFAULT_SORT.sortField, REPORT_CONFIG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(event: CDTNNPaginatorState): void {
    this.store.setCurrentPage(Math.max(0, event.currentPage - 1));
    this.store.setPageSize(event.recordPerPage);
    this.fetchList();
  }

  /**
   * Mở dialog thiết kế báo cáo (metadata + template .jrxml).
   *
   * Chế độ SỬA / NHÂN BẢN cần nội dung .jrxml nên phải nạp chi tiết trước — API danh sách cố ý
   * KHÔNG trả `designTemplate` để payload không phình.
   */
  openDesigner(mode: ReportDialogMode, row?: ReportConfig): void {
    if (!row) {
      this.showDesigner(mode);
      return;
    }
    this.service.getDetail(row.reportConfigId).subscribe({
      next: (detail) => this.showDesigner(mode, detail),
      // Lỗi HTTP đã có toast từ AppInterceptor (Rule §6) -> ở đây chỉ không mở designer.
      error: () => undefined,
    });
  }

  /** Cấu hình tham số của báo cáo — dialog riêng, có lưới vị trí và nguồn dữ liệu. */
  openParameterConfig(row: ReportConfig): void {
    this.dialogService
      .openDialog(ParameterConfigDialogComponent, { report: row }, { width: '90vw' })
      .subscribe();
  }

  /**
   * Xoá **mềm** (Rule §11.13) — câu chữ hộp xác nhận lấy từ `CrudFeedbackService` theo
   * component doc §confirmmodal, không tự chế riêng cho màn này (§11.7).
   */
  confirmDelete(row: ReportConfig): void {
    if (Number(row.status) !== REPORT_STATUS.ACTIVE) {
      this.feedback.showWarning('common.recordInactive');
      return;
    }
    this.feedback.confirmSoftDelete({
      delete$: () => this.service.delete(row.reportConfigId),
      successKey: 'common.recordInactive',
      onDone: () => this.fetchList(),
    });
  }

  private showDesigner(mode: ReportDialogMode, editData?: ReportConfig): void {
    this.dialogService
      .openDialog(ReportDesignerDialogComponent, { mode, editData }, { width: '1100px' })
      .subscribe((result) => {
        if (!result) {
          return;
        }
        const messageKey =
          mode === 'edit' ? 'reportConfig.message.updateSuccess' : 'reportConfig.message.createSuccess';
        this.feedback.showSuccess(messageKey);
        if (mode !== 'edit') {
          this.store.setCurrentPage(0);
        }
        this.fetchList();
      });
  }

  /** Nhóm báo cáo + kết nối CSDL: nạp song song, dùng cho cả ô lọc và dialog. */
  private loadDropdowns(): void {
    forkJoin({
      groups: this.groupService.getOptions(),
      connections: this.connectionService.getOptions(),
    }).subscribe({
      next: ({ groups, connections }) => {
        this.store.setGroupOptions(groups.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id })));
        this.store.setConnectionOptions(
          connections.map((row) => ({ label: `${row.code} - ${row.name}`, value: row.id })),
        );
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
