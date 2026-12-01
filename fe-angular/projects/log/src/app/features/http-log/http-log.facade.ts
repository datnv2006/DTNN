import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { HttpLogDetailDialogComponent } from './components/http-log-detail-dialog/http-log-detail-dialog.component';
import {
  HTTP_LOG_DEFAULT_RANGE_DAYS,
  HTTP_LOG_DEFAULT_SORT,
} from './constants/http-log.const';
import type { HttpLog, HttpLogDetail, HttpLogPageResponse, HttpLogSearchCriteria } from './dto/http-log.dto';
import { HttpLogService } from './services/http-log.service';
import { HttpLogStore } from './store/http-log.store';

/**
 * Điều phối màn tra log lượt gọi HTTP. Component CHỈ được gọi facade (Rule §3).
 *
 * Màn **read-only** — không Thêm/Sửa/Xoá, nên không cần `CrudFeedbackService`.
 */
@Injectable()
export class HttpLogFacade extends FacadeRegistry {
  private readonly service = inject(HttpLogService);
  private readonly store = inject(HttpLogStore);
  private readonly dialogService = inject(CommonDialogService);

  private currentCriteria: HttpLogSearchCriteria = {};
  /** Đang xem trọn vết theo `requestId` (đã bỏ khoảng thời gian + sắp Bắt đầu tăng dần). */
  private tracing = false;

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  init(): void {
    // BẮT BUỘC có khoảng thời gian mặc định. `http_exchange_log` 417k doc (đo DEV 2026-09-08);
    // mở màn mà không lọc là quét cả collection.
    this.currentCriteria = { ...this.defaultRangeCriteria() };
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  /**
   * Khoảng mặc định (đổ vào 2 ô `cmm-calendar` của form) để màn hình hiển thị lại cho người dùng
   * thấy nó đang lọc gì: từ 00:00:00 của `HTTP_LOG_DEFAULT_RANGE_DAYS` ngày trước tới 23:59:59 hôm nay.
   */
  defaultRange(): { startedAtFrom: Date; startedAtTo: Date } {
    const from = new Date();
    from.setDate(from.getDate() - HTTP_LOG_DEFAULT_RANGE_DAYS);
    from.setHours(0, 0, 0, 0);
    const to = new Date();
    to.setHours(23, 59, 59, 0);
    return { startedAtFrom: from, startedAtTo: to };
  }

  /** Đang ở chế độ Xem trọn vết — component dựa vào đây để biết lần tìm sau là "thoát trọn vết". */
  isTracing(): boolean {
    return this.tracing;
  }

  search(criteria: HttpLogSearchCriteria): void {
    // Thoát trọn vết (bỏ Mã request) ⇒ trả sắp xếp mặc định Bắt đầu giảm dần. Còn giữ Mã request
    // thì vẫn là trọn vết, giữ thứ tự tăng dần để đọc theo dòng thời gian.
    if (this.tracing && !criteria.requestId) {
      this.tracing = false;
      this.store.setSort(HTTP_LOG_DEFAULT_SORT.sortField, HTTP_LOG_DEFAULT_SORT.sortDirection);
    }
    this.currentCriteria = { ...criteria };
    // Đổi điều kiện lọc -> về trang 1 (Rule §11.5).
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  reset(): void {
    this.tracing = false;
    this.currentCriteria = { ...this.defaultRangeCriteria() };
    this.store.setCurrentPage(0);
    this.store.setSort(HTTP_LOG_DEFAULT_SORT.sortField, HTTP_LOG_DEFAULT_SORT.sortDirection);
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

  /** Mở popup chi tiết: headers + body cả 2 chiều. */
  openDetail(row: HttpLog): void {
    this.service.getDetail(row.id).subscribe({
      next: (detail: HttpLogDetail): void => {
        this.dialogService.openDialog(HttpLogDetailDialogComponent, { detail }, { width: '1100px' }).subscribe();
      },
    });
  }

  /**
   * Xem trọn vết một request nghiệp vụ: lọc theo `requestId` và **xoá khoảng thời gian**.
   *
   * Phải xoá khoảng thời gian: lượt outbound có thể rơi sang phút/giờ sau lượt inbound, giữ
   * khoảng cũ là mất đúng những dòng người dùng đang muốn xem.
   */
  traceByRequestId(requestId: string): void {
    this.tracing = true;
    this.currentCriteria = { requestId };
    this.store.setCurrentPage(0);
    this.store.setSort('startedAt', 'ASC');
    this.fetchList();
  }

  private defaultRangeCriteria(): { startedAtFrom: string; startedAtTo: string } {
    const { startedAtFrom, startedAtTo } = this.defaultRange();
    return { startedAtFrom: toLocalDateTimeParam(startedAtFrom), startedAtTo: toLocalDateTimeParam(startedAtTo) };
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
        next: (res: HttpLogPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }
}

/**
 * Backend nhận `LocalDateTime` -> phải là `yyyy-MM-ddTHH:mm:ss` **không có `Z`**, theo giờ máy.
 *
 * KHÔNG dùng `toISOString()`: nó đổi sang UTC, giờ VN lệch 7 tiếng và người dùng chọn "hôm nay"
 * lại nhận dữ liệu của hôm qua.
 *
 * Gửi tới GIÂY — backend coi mốc "Đến" là bao trọn cả giây đó (`startedAt` lưu tới mili giây).
 *
 * Cố ý KHÔNG dùng `toApiDateTime` của `@utils/format-date`: hàm đó ra RFC 3339 có offset
 * (`+07:00`), còn filter này là `LocalDateTime`.
 */
export function toLocalDateTimeParam(d: Date): string {
  const p = (n: number): string => String(n).padStart(2, '0');
  const date = `${d.getFullYear()}-${p(d.getMonth() + 1)}-${p(d.getDate())}`;
  return `${date}T${p(d.getHours())}:${p(d.getMinutes())}:${p(d.getSeconds())}`;
}
