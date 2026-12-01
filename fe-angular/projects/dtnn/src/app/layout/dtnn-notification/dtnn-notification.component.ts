import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, DestroyRef, inject, output, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router } from '@angular/router';
import { CmmButtonComponent } from '@cdtnn-core/ui';
import { finalize, type Observable, race, ReplaySubject, type Subscription, switchMap, take, timer } from 'rxjs';
import { DtnnNotificationService } from './dtnn-notification.service';
import { isOwnRoute, resolveNotificationLink } from './notification-link.util';
import type { InboxNotification, InboxPage } from './notification.dto';

/** Chờ tối đa chừng này cho markRead xong trước khi rời sang app khác (tải lại trang sẽ huỷ request đang bay). */
const EXTERNAL_NAV_WAIT_MS = 1500;

const GENERIC_ERROR = 'Không thể tải hộp thư thông báo. Vui lòng thử lại.';

@Component({
  selector: 'dtnn-notification',
  standalone: true,
  imports: [DatePipe, CmmButtonComponent],
  templateUrl: './dtnn-notification.component.html',
  styleUrl: './dtnn-notification.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DtnnNotificationComponent {
  readonly notificationService = inject(DtnnNotificationService);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
  private searchRequest?: Subscription;

  readonly notificationClosed = output<void>();
  readonly items = signal<InboxNotification[]>([]);
  readonly loading = signal(false);
  readonly loadingMore = signal(false);
  readonly error = signal<string | null>(null);
  readonly hasMore = signal(false);
  readonly markingIds = signal<ReadonlySet<string>>(new Set());
  private currentPage = 1;
  private searchRequestSequence = 0;

  constructor() {
    this.notificationService.notificationRefresh$
      .pipe(
        switchMap(() => timer(500)),
        takeUntilDestroyed(this.destroyRef),
      )
      .subscribe(() => this.loadPage(1));

    this.loadPage(1);
  }

  loadMore(): void {
    if (!(this.loadingMore() || this.loading()) && this.hasMore()) {
      this.loadPage(this.currentPage + 1);
    }
  }

  retry(): void {
    this.loadPage(1);
  }

  /**
   * Click / Enter trên thẻ. Bỏ qua: Enter đang đứng ở nút con (nút "Đánh dấu đã đọc" tự xử lý) và
   * click vào liên kết `<a>` trong nội dung HTML (để trình duyệt mở liên kết đó, không mở màn của thẻ).
   */
  handleActivate(event: Event, item: InboxNotification): void {
    if (event.type === 'keydown' && event.target !== event.currentTarget) {
      return;
    }
    if ((event.target as Element | null)?.closest?.('a')) {
      return;
    }
    this.open(item);
  }

  /** Bấm thẻ thông báo: đánh dấu đã đọc, có link hợp lệ thì đóng hộp thư và mở màn. */
  open(item: InboxNotification): void {
    const marked$ = this.markAsRead(item);
    const link = resolveNotificationLink(item.link);
    if (!link) {
      return;
    }
    this.notificationClosed.emit();
    if (link.startsWith('/') && isOwnRoute(link, this.router)) {
      void this.router.navigateByUrl(link);
      return;
    }
    // App khác (cùng domain khác public path, hoặc URL tuyệt đối của app WEB khác domain) — router của app
    // này không biết route đó. Tải lại trang sẽ
    // huỷ request markRead đang bay, nên chờ nó xong (thành công hoặc lỗi) tối đa EXTERNAL_NAV_WAIT_MS.
    race(marked$, timer(EXTERNAL_NAV_WAIT_MS))
      .pipe(take(1))
      .subscribe(() => window.location.assign(link));
  }

  /** Trả về luồng phát 1 lần khi lời gọi đánh dấu kết thúc (kể cả lỗi / không cần gọi). */
  markAsRead(item: InboxNotification): Observable<void> {
    const done$ = new ReplaySubject<void>(1);
    if (item.readAt || this.markingIds().has(item.id)) {
      done$.next();
      done$.complete();
      return done$;
    }

    this.markingIds.update((ids) => new Set(ids).add(item.id));
    this.notificationService
      .markRead(item.id)
      .pipe(
        finalize(() => {
          this.markingIds.update((ids) => {
            const next = new Set(ids);
            next.delete(item.id);
            return next;
          });
          done$.next();
          done$.complete();
        }),
      )
      .subscribe({
        next: (updated: boolean) => {
          if (updated) {
            this.items.update((items) =>
              items.map((current) =>
                current.id === item.id ? { ...current, readAt: new Date().toISOString() } : current,
              ),
            );
            this.notificationService.refreshUnreadCount().subscribe({
              error: (error: unknown) => console.error('Không thể đồng bộ số thông báo chưa đọc.', error),
            });
          }
        },
        error: (error: unknown) => {
          console.error('Không thể đánh dấu thông báo đã đọc.', error);
          this.error.set('Không thể cập nhật trạng thái đã đọc. Vui lòng thử lại.');
        },
      });
    return done$;
  }

  private loadPage(page: number): void {
    this.searchRequest?.unsubscribe();
    const requestSequence = ++this.searchRequestSequence;
    this.error.set(null);
    if (page === 1) {
      this.loading.set(true);
      this.loadingMore.set(false);
    } else {
      this.loadingMore.set(true);
      this.loading.set(false);
    }

    this.searchRequest = this.notificationService
      .search(page)
      .pipe(
        finalize(() => {
          if (requestSequence === this.searchRequestSequence) {
            this.loading.set(false);
            this.loadingMore.set(false);
          }
        }),
      )
      .subscribe({
        next: (result: InboxPage) => {
          this.currentPage = page;
          this.items.update((current) => (page === 1 ? result.content : [...current, ...result.content]));
          this.hasMore.set(result.pageNumber + 1 < result.totalPages);
        },
        error: (error: unknown) => {
          console.error('Không thể tải hộp thư thông báo.', error);
          this.error.set(GENERIC_ERROR);
        },
      });
  }
}
