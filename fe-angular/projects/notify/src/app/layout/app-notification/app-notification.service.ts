import { HttpContext } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiNotify } from '@core/api.notify.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { catchError, EMPTY, map, type Observable, Subject, Subscription, switchMap, tap, timer } from 'rxjs';
import type { InboxPage, InboxSearchRequest, UnreadCountResponse } from './notification.dto';

const NOTIFICATION_PAGE_SIZE = 10;
const UNREAD_REFRESH_INTERVAL_MS = 10_000;

/**
 * Mọi lời gọi hộp thư đều chạy ngầm và tự xử lý lỗi (hiện tại chỗ / thử lại ngầm) -> tắt toast lỗi
 * toàn cục VÀ loading toàn cục (overlay/progress), kẻo polling khóa cả trang.
 */
const silentContext = (requestId: string): HttpContext =>
  new HttpContext()
    .set(HttpApiService.REQUEST_ID, requestId)
    .set(SKIP_ERROR_TOAST, true)
    .set(SKIP_GLOBAL_LOADING, true);

@Injectable({ providedIn: 'root' })
export class AppNotificationService {
  private readonly http = inject(AppHttpApiService);
  private readonly notificationRefreshSubject = new Subject<void>();
  private unreadPoll?: Subscription;
  private started = false;

  readonly unreadCount = signal(0);
  readonly unreadCountError = signal(false);
  readonly notificationRefresh$ = this.notificationRefreshSubject.asObservable();

  search(page: number): Observable<InboxPage> {
    const body: InboxSearchRequest = {
      filter: {},
      pagination: { page, size: NOTIFICATION_PAGE_SIZE },
      sorts: [],
    };

    return this.http.post<InboxPage, InboxSearchRequest>(null, body, apiNotify.notification.inboxSearch, {
      context: silentContext('NOTIFICATION_INBOX_SEARCH'),
    });
  }

  refreshUnreadCount(): Observable<number> {
    return this.http
      .get<UnreadCountResponse>(null, apiNotify.notification.unreadCount, {
        context: silentContext('NOTIFICATION_UNREAD_COUNT'),
      })
      .pipe(
        map((response) => {
          if (typeof response?.unreadCount !== 'number') {
            throw new TypeError('notify-service returned an invalid unreadCount response');
          }
          return response.unreadCount;
        }),
        tap((count) => {
          this.unreadCount.set(count);
          this.unreadCountError.set(false);
        }),
      );
  }

  markRead(id: string): Observable<boolean> {
    const endpoint = apiNotify.notification.markRead.replace('{id}', encodeURIComponent(id));
    return this.http
      .post<{ updated: boolean }, null>(null, null, endpoint, {
        context: silentContext('NOTIFICATION_MARK_READ'),
      })
      .pipe(map((response) => response.updated));
  }

  startPolling(): void {
    if (this.started) {
      return;
    }
    this.started = true;

    this.unreadPoll = timer(0, UNREAD_REFRESH_INTERVAL_MS)
      .pipe(
        switchMap(() =>
          this.refreshUnreadCount().pipe(
            catchError((error: unknown) => {
              this.unreadCountError.set(true);
              console.error('Không thể cập nhật số thông báo chưa đọc.', error);
              return EMPTY;
            }),
            tap(() => this.notificationRefreshSubject.next()),
          ),
        ),
      )
      .subscribe();
  }

  stopPolling(): void {
    this.started = false;
    this.unreadPoll?.unsubscribe();
    this.unreadPoll = undefined;
    this.unreadCount.set(0);
    this.unreadCountError.set(false);
  }
}
