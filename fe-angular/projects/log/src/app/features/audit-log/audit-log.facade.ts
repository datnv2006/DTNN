import { computed, inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { AuditClientAppService } from '../audit-client-app/services/audit-client-app.service';
import { AuditLogDetailDialogComponent } from './components/audit-log-detail-dialog/audit-log-detail-dialog.component';
import { AUDIT_LOG_DEFAULT_RANGE_DAYS, AUDIT_LOG_DEFAULT_SORT } from './constants/audit-log.const';
import type {
  AuditLog,
  AuditLogDetail,
  AuditLogPageResponse,
  AuditLogSearchCriteria,
} from './dto/audit-log.dto';
import { AuditLogService } from './services/audit-log.service';
import { AuditLogStore } from './store/audit-log.store';
import { resolveAppName, toAppFilterOptions } from './util/audit-app-lookup.util';

/**
 * Điều phối màn tra lịch sử thay đổi dữ liệu. Component CHỈ được gọi facade (Rule §3).
 *
 * Màn này **read-only** — không có Thêm/Sửa/Xoá, nên facade không cần `CrudFeedbackService`.
 */
@Injectable()
export class AuditLogFacade extends FacadeRegistry {
  private readonly service = inject(AuditLogService);
  private readonly store = inject(AuditLogStore);
  private readonly appService = inject(AuditClientAppService);
  private readonly dialogService = inject(CommonDialogService);

  private currentCriteria: AuditLogSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;
  /** Option dropdown lọc Ứng dụng (`appCode - appName`, gồm cả app ngừng dùng). */
  readonly appOptions = computed(() => toAppFilterOptions(this.store.getApps()));

  init(): void {
    this.loadApps();
    // BẮT BUỘC có khoảng thời gian mặc định: collection log rất lớn, mở màn mà query toàn bộ
    // là quét cả collection (chỉ số ix_audit_sync_time không phủ trường hợp không filter).
    this.currentCriteria = { ...this.defaultRange() };
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  /** Khoảng ngày mặc định để màn hình hiển thị lại cho người dùng thấy nó đang lọc gì. */
  defaultRange(): { fromDate: string; toDate: string } {
    const to = new Date();
    const from = new Date();
    from.setDate(from.getDate() - AUDIT_LOG_DEFAULT_RANGE_DAYS);
    return { fromDate: toApiDate(from), toDate: toApiDate(to) };
  }

  search(criteria: AuditLogSearchCriteria): void {
    this.currentCriteria = { ...criteria };
    // Đổi điều kiện lọc -> về trang 1 (Rule §11.5).
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  reset(): void {
    this.currentCriteria = { ...this.defaultRange() };
    this.store.setCurrentPage(0);
    this.store.setSort(AUDIT_LOG_DEFAULT_SORT.sortField, AUDIT_LOG_DEFAULT_SORT.sortDirection);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    // `currentPage` là 1-based (bắt buộc trong `CDTNNPaginatorState`), store giữ 0-based.
    // Trước đây đọc `state.page`/`state.rows` — 2 field tuỳ chọn mà `cdtnn-paginator` không phát,
    // nên bấm sang trang/đổi số dòng đều không có tác dụng.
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

  /** Tên app theo mã (fallback mã thô, null thì hiện dấu gạch) — dùng chung cho cột lưới. */
  appName(appCode?: string | null): string {
    return resolveAppName(this.store.getApps(), appCode);
  }

  /** Mở popup chi tiết: diff từng cột old -> new. */
  openDetail(row: AuditLog): void {
    this.service.getDetail(row.id).subscribe({
      next: (detail: AuditLogDetail): void => {
        const appName = this.appName(detail.appCode ?? row.appCode);
        this.dialogService
          .openDialog(AuditLogDetailDialogComponent, { detail, appName }, { width: '900px' })
          .subscribe();
      },
    });
  }

  /** Lỗi nạp danh mục app KHÔNG chặn màn: lưới rơi về hiện mã thô, dropdown rỗng. */
  private loadApps(): void {
    this.appService.list().subscribe({
      next: (apps) => this.store.setApps(apps ?? []),
      // Lỗi HTTP đã được AppInterceptor toast; nuốt ở đây để không thành lỗi chưa xử lý.
      error: (): void => this.store.setApps([]),
    });
  }

  private fetchList(): void {
    this.store.setLoading(true);
    this.service
      .search({
        ...this.currentCriteria,
        // Backend nhận page 1-based (quy ước FE của dự án), store giữ 0-based cho paginator.
        page: this.store.getCurrentPage() + 1,
        pageSize: this.store.getPageSize(),
        sortField: this.store.getSortField(),
        sortDirection: this.store.getSortDirection(),
      })
      .subscribe({
        next: (res: AuditLogPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }
}

/**
 * Giá trị cho `<input type="date">` (`yyyy-MM-dd`). Service đổi sang `LocalDateTime` trước khi gửi.
 * Không dùng `toISOString()` — nó đổi sang UTC, giờ VN lệch 7 tiếng.
 */
function toApiDate(d: Date): string {
  const p = (n: number) => String(n).padStart(2, '0');
  return `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
}
