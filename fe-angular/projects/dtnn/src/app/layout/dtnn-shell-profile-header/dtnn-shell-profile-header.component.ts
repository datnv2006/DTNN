import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, HostListener, computed, inject, input, output, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router } from '@angular/router';
import { filter, map, startWith } from 'rxjs';
import {
  CdtnnShellHeaderComponent,
  CdtnnSettingsDialogComponent,
  CmmButtonComponent,
  type CdtnnShellMenuItem,
} from '@cdtnn-core/ui';
import { CurrentUserService } from '@core/services/current-user.service';
import { DtnnNotificationComponent } from '@layout/dtnn-notification/dtnn-notification.component';
import { DtnnNotificationService } from '@layout/dtnn-notification/dtnn-notification.service';

/**
 * Màn form chứng từ (xem · sửa · lập mới), cùng một `DynamicDocumentWorkspaceComponent`:
 * - Nhập/xuất hàng: `/document-dynamic/menu/<mã menu>/<id|create>` hoặc `/document-dynamic/<import|export>/<id|create>`.
 * - QLCL: `/quality/<quy-trinh-kiem-tra-kho|kiem-tra-chat-luong>/<id|create>`.
 * Màn danh sách (thiếu đoạn cuối) vẫn hiện breadcrumb.
 */
const DOCUMENT_FORM_ROUTE =
  /^\/(?:document-dynamic\/(?:menu\/[^/?#]+|import|export)|quality\/(?:quy-trinh-kiem-tra-kho|kiem-tra-chat-luong))\/[^/?#]+/;

@Component({
  selector: 'dtnn-shell-profile-header',
  standalone: true,
  imports: [CdtnnShellHeaderComponent, CdtnnSettingsDialogComponent, CmmButtonComponent, DtnnNotificationComponent],
  templateUrl: './dtnn-shell-profile-header.component.html',
  styleUrl: './dtnn-shell-profile-header.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DtnnShellProfileHeaderComponent {
  private readonly currentUserService = inject(CurrentUserService);
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  private readonly destroyRef = inject(DestroyRef);
  private readonly router = inject(Router);
  readonly notifications = inject(DtnnNotificationService);

  /** Màn form chứng từ không hiện breadcrumb (mục cuối là id bản ghi, không có nghĩa với người dùng). */
  readonly hideBreadcrumb = toSignal(
    this.router.events.pipe(
      filter((e): e is NavigationEnd => e instanceof NavigationEnd),
      map((e) => DOCUMENT_FORM_ROUTE.test(e.urlAfterRedirects)),
      startWith(DOCUMENT_FORM_ROUTE.test(this.router.url)),
    ),
    { initialValue: false },
  );

  readonly items = input.required<readonly CdtnnShellMenuItem[]>();
  readonly profile = computed(() => this.currentUserService.user());
  readonly fullName = computed(() => this.profile()?.fullName ?? '');
  readonly initials = computed(() => {
    const nameParts = this.fullName().trim().split(/\s+/).filter(Boolean);
    return nameParts.length > 1
      ? `${nameParts[0][0]}${nameParts[nameParts.length - 1][0]}`.toLocaleUpperCase('vi')
      : (nameParts[0]?.slice(0, 2).toLocaleUpperCase('vi') ?? '');
  });
  readonly profileOpen = signal(false);
  readonly notificationOpen = signal(false);
  readonly settingsOpen = signal(false);
  readonly logout = output<void>();

  constructor() {
    this.notifications.startPolling();
    this.destroyRef.onDestroy(() => this.notifications.stopPolling());
    this.currentUserService.load().subscribe({
      error: () => this.currentUserService.user.set(null),
    });
  }

  @HostListener('document:click', ['$event'])
  closeProfileOnOutsideClick(event: MouseEvent): void {
    if (!this.elementRef.nativeElement.contains(event.target as Node)) {
      this.profileOpen.set(false);
      this.notificationOpen.set(false);
    }
  }

  @HostListener('click', ['$event'])
  onHeaderClick(event: MouseEvent): void {
    if (!(event.target instanceof Element) || !event.target.closest('.hdr .ico-bell')) {
      return;
    }
    this.profileOpen.set(false);
    this.notificationOpen.update((open) => !open);
  }

  toggleProfile(): void {
    this.notificationOpen.set(false);
    this.profileOpen.update((open) => !open);
  }

  openSettings(): void {
    this.profileOpen.set(false);
    this.settingsOpen.set(true);
  }

  signOut(): void {
    this.profileOpen.set(false);
    this.notificationOpen.set(false);
    this.notifications.stopPolling();
    this.logout.emit();
  }
}