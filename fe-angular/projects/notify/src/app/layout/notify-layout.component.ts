import { ChangeDetectionStrategy, Component, DestroyRef, ElementRef, HostListener, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';
import { MenuPanelUtil } from '@components/menu-panel/menu-panel.util';
import { CdtnnShellFrameComponent } from '@cdtnn-core/ui';
import { AppNotificationComponent } from '@layout/app-notification/app-notification.component';
import { AppNotificationService } from '@layout/app-notification/app-notification.service';
import { MenuItem } from 'primeng/api';
import { createNotifyMenu } from './notify-menu.const';

/**
 * Khung màn của app: `<cdtnn-shell-frame>` của `@cdtnn-core/ui` (sidebar + header + breadcrumb),
 * menu riêng ở `notify-menu.const.ts`. Highlight mục menu đồng bộ theo URL ở đây vì shell chỉ vẽ.
 */
@Component({
  selector: 'ntf-layout',
  standalone: true,
  imports: [RouterOutlet, CdtnnShellFrameComponent, AppNotificationComponent],
  templateUrl: './notify-layout.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  // Neo panel hộp thư dưới header của shell-frame (chiều cao header theo preset).
  styles: ['.inbox-anchor { position: fixed; top: 0; left: 0; right: 0; height: var(--cdtnn-header-height, 64px); pointer-events: none; z-index: 1000; } .inbox-anchor > * { pointer-events: auto; }'],
})
export class NotifyLayoutComponent {
  private readonly elementRef = inject(ElementRef<HTMLElement>);
  /** Hộp thư kênh WEB của app này (`NOTIFY_WEB_APP_CODE`) — đếm chưa đọc định kỳ cho badge chuông. */
  readonly notifications = inject(AppNotificationService);
  readonly notificationOpen = signal(false);
  private readonly router = inject(Router);


  readonly items = signal<MenuItemPanel[]>(createNotifyMenu());

  constructor() {
    this.notifications.startPolling();
    inject(DestroyRef).onDestroy(() => this.notifications.stopPolling());
    // Đồng bộ highlight theo URL: mở trực tiếp link/bookmark hoặc F5 thì chưa có click nào, không
    // đồng bộ thì sidebar sáng sai mục. Subscribe trong constructor bắt được cả lần điều hướng đầu
    // (router activate component TRƯỚC khi phát NavigationEnd).
    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((e) => this.syncActiveFromUrl(e.urlAfterRedirects));

    this.syncActiveFromUrl(this.router.url);
  }

  private syncActiveFromUrl(url: string): void {
    // Bỏ query/fragment: designer deep-link `?mode=create&id=…` vẫn phải sáng mục "Thiết kế quy trình".
    const path = url.split(/[?#]/)[0];
    const chain = this.findLeafChain(this.items(), path);
    if (!chain.length) {
      return;
    }
    // Mở MỌI cấp cha, không thì mục được đánh dấu nằm trong nhóm đang đóng: menu chưa
    // render leaf nào lúc mới tải, nên highlight có mà người dùng không thấy. Menu sâu 3 cấp nên
    // phải mở cả nhóm gốc lẫn nhóm con — mở mỗi nhóm gốc là leaf vẫn khuất.
    for (const ancestor of chain.slice(0, -1)) {
      ancestor.expanded = true;
    }
    const leaf = chain.at(-1);
    if (leaf) {
      this.markActive(leaf);
    }
  }

  /**
   * Tìm leaf khớp `path`, trả về CẢ ĐƯỜNG từ nhóm gốc xuống leaf (`[]` nếu không khớp).
   *
   * Đệ quy theo chiều sâu chứ không cố định 2 cấp: `notify-menu.const.ts` đã sâu 3 cấp và còn có thể
   * sâu hơn. Cần cả đường vì caller phải mở từng cấp cha một.
   */
  private findLeafChain(items: MenuItem[], path: string): MenuItem[] {
    for (const item of items) {
      if (item.items?.length) {
        const sub = this.findLeafChain(item.items, path);
        if (sub.length) {
          return [item, ...sub];
        }
        continue;
      }
      if (typeof item.routerLink === 'string' && path.startsWith(item.routerLink)) {
        return [item];
      }
    }
    return [];
  }

  /**
   * `MenuPanelUtil` sửa thẳng vào object item chứ không trả về cây mới, nên signal không tự phát
   * tín hiệu. Component lại là OnPush → phải set lại bằng mảng có reference mới để view vẽ lại.
   */
  private markActive(item: MenuItem): void {
    const tree = this.items();
    MenuPanelUtil.handleActiveItemWithSingleChoose(item, tree);
    this.items.set([...tree]);
  }

  /** Bấm chuông của header (shell-frame dựng, không có output) -> bật/tắt hộp thư; bấm ra ngoài thì đóng. */
  @HostListener('document:click', ['$event'])
  onDocumentClick(event: MouseEvent): void {
    const target = event.target instanceof Element ? event.target : null;
    if (target?.closest('.hdr .ico-bell')) {
      this.notificationOpen.update((open) => !open);
      return;
    }
    if (target && !target.closest('app-inbox-notification') && this.elementRef.nativeElement.contains(target)) {
      this.notificationOpen.set(false);
    }
  }
}
