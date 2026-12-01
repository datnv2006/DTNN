import { inject, Injectable } from '@angular/core';
import { CDTNNPaginatorState, CommonDialogService } from '@cdtnn-core/ui';
import { FacadeRegistry } from '@core/base/facade-registry';
import { CrudFeedbackService } from '@core/services/crud-feedback.service';
import { type Observable, tap } from 'rxjs';
import { SendLogDetailDialogComponent } from './components/send-log-detail-dialog/send-log-detail-dialog.component';
import { SEND_LOG_DEFAULT_RANGE_DAYS } from './constants/send-log.const';
import type { NotifySendLog, SendLogPageResponse, SendLogSearchCriteria } from './dto/send-log.dto';
import { SendLogService } from './services/send-log.service';
import { SendLogStore } from './store/send-log.store';

/**
 * Điều phối màn tra cứu log gửi thông báo. Component CHỈ được gọi facade (Rule §3).
 *
 * Khuôn gốc: `projects/log/.../http-log` — cùng dạng "màn tra log": lọc nâng cao + phân trang
 * server-side + dialog chi tiết, KHÔNG có thêm/sửa/xoá.
 */
@Injectable()
export class SendLogFacade extends FacadeRegistry {
  private readonly service = inject(SendLogService);
  private readonly store = inject(SendLogStore);
  private readonly dialogService = inject(CommonDialogService);
  private readonly feedback = inject(CrudFeedbackService);

  private currentCriteria: SendLogSearchCriteria = {};

  readonly list = this.store.getList;
  readonly totalRecords = this.store.getTotalRecords;
  readonly loading = this.store.getLoading;
  readonly currentPage = this.store.getCurrentPage;
  readonly pageSize = this.store.getPageSize;

  /**
   * Mở màn là đã có khoảng thời gian mặc định.
   *
   * KHÔNG mở màn với điều kiện rỗng: `notify_send_log` sinh 1 document cho MỖI (người nhận × kênh)
   * và mỗi document chứa nội dung đã render — không giới hạn thời gian là quét cả collection.
   */
  init(): void {
    this.currentCriteria = { ...defaultRange() };
    this.fetchList();
  }

  destroy(): void {
    this.store.reset();
  }

  /** Khoảng thời gian mặc định để component đổ vào form lúc mở màn. */
  defaultRangeDates(): { from: Date; to: Date } {
    const to = new Date();
    const from = new Date();
    from.setDate(from.getDate() - SEND_LOG_DEFAULT_RANGE_DAYS);
    return { from, to };
  }

  search(criteria: SendLogSearchCriteria): void {
    this.currentCriteria = criteria;
    // Đổi điều kiện lọc thì về trang 1 (Rule §11.5) — không thì đang ở trang 5 mà kết quả mới
    // chỉ có 2 trang, người dùng thấy bảng rỗng và tưởng không có dữ liệu.
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  reset(): void {
    this.currentCriteria = { ...defaultRange() };
    this.store.setCurrentPage(0);
    this.fetchList();
  }

  changePage(state: CDTNNPaginatorState): void {
    // `currentPage` là 1-based (bắt buộc trong `CDTNNPaginatorState`), store giữ 0-based.
    this.store.setCurrentPage(Math.max(0, (state.currentPage ?? 1) - 1));
    this.store.setPageSize(state.recordPerPage);
    this.fetchList();
  }

  changeSort(event: { field?: string; order?: number }): void {
    if (!event.field) {
      return;
    }
    this.store.setSort(event.field, event.order === 1 ? 'ASC' : 'DESC');
    this.fetchList();
  }

  /**
   * Mở dialog chi tiết.
   *
   * Dùng LUÔN dòng đang có trong bảng, KHÔNG gọi API chi tiết: `POST /notify-send-log/search` đã
   * trả về đủ mọi field (kể cả `renderedBody`, `providerResponse`, `variables`) nên không có gì
   * để lấy thêm. Backend cũng không có endpoint chi tiết cho log gửi.
   */
  openDetail(row: NotifySendLog): void {
    this.dialogService
      .openDialog(SendLogDetailDialogComponent, { detail: row, resend: (id: string) => this.resend(id) },
        { width: '1100px' })
      .subscribe();
  }

  /**
   * Gửi lại tay một lượt lỗi. Thành công (về HTTP) thì báo + tải lại bảng để thấy trạng thái mới; lỗi HTTP
   * do `AppInterceptor` toast sẵn — không toast lần nữa (§6).
   */
  resend(id: string): Observable<NotifySendLog> {
    return this.service.resend(id).pipe(
      tap((): void => {
        this.feedback.showSuccess('sendLog.message.resendDone');
        this.fetchList();
      }),
    );
  }

  /**
   * Xem trọn một sự kiện: mọi người nhận, mọi kênh của cùng `correlationId`.
   *
   * **Xoá khoảng thời gian** — một sự kiện gửi cho nhiều kênh có thể trải qua ranh giới ngày nếu
   * có kênh retry; giữ khoảng cũ là mất đúng những dòng người dùng đang muốn xem. Cùng lý do với
   * `traceByRequestId` của màn log HTTP.
   */
  traceByCorrelationId(correlationId: string): void {
    this.currentCriteria = { correlationId };
    this.store.setCurrentPage(0);
    this.store.setSort('createdAt', 'ASC');
    this.fetchList();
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
        next: (res: SendLogPageResponse): void => {
          this.store.setList(res.content ?? [], res.totalElements ?? 0);
          this.store.setLoading(false);
        },
        error: (): void => this.store.setLoading(false),
      });
  }
}

function defaultRange(): { createdFrom: string; createdTo: string } {
  const to = new Date();
  const from = new Date();
  from.setDate(from.getDate() - SEND_LOG_DEFAULT_RANGE_DAYS);
  return { createdFrom: toApiInstant(from, false), createdTo: toApiInstant(to, true) };
}

/**
 * ⚠️ **NGƯỢC với màn log HTTP.**
 *
 * `NotifySendLogFilterRequest.createdFrom/createdTo` là **`Instant`**, không phải `LocalDateTime`
 * như `HttpLogFilterRequest.startedAtFrom`. `Instant` PHẢI có múi giờ (`Z` hoặc offset), còn
 * `LocalDateTime` thì KHÔNG được có.
 *
 * Nên ở màn này dùng `toISOString()` là đúng — trong khi ở màn log HTTP thì `toISOString()` là
 * sai (nó đổi sang UTC, giờ VN lệch 7 tiếng, người dùng chọn "hôm nay" lại nhận dữ liệu hôm qua).
 * Với `Instant` thì chuyển sang UTC chính là điều cần: mốc thời gian tuyệt đối, backend so đúng.
 *
 * Copy hàm `toApiDateTime` của màn log HTTP sang đây là gửi chuỗi không có `Z` cho một field
 * `Instant` -> Jackson từ chối parse, HTTP 400.
 */
function toApiInstant(d: Date, endOfDay: boolean): string {
  const x = new Date(d);
  if (endOfDay) {
    x.setHours(23, 59, 59, 999);
  } else {
    x.setHours(0, 0, 0, 0);
  }
  return x.toISOString();
}
