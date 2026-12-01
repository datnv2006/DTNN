import { ChangeDetectionStrategy, Component, HostListener, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterOutlet } from '@angular/router';
import { filter } from 'rxjs';
import type { MenuItemPanel } from '@components/menu-panel/menu-item-panel.model';
import { MenuPanelUtil } from '@components/menu-panel/menu-panel.util';
import { CdtnnShellSidebarComponent } from '@cdtnn-core/ui';
import { DtnnShellProfileHeaderComponent } from '@layout/dtnn-shell-profile-header/dtnn-shell-profile-header.component';
import { TokenService } from '@core/services/token.service';
import { AuthService } from '@features/auth/services/auth.service';
import { MenuItem } from 'primeng/api';
import { SidebarMenuService } from '@core/services/sidebar-menu.service';
import { toSidebarItems } from './sidebar-menu.util';

/**
 * Khung màn của app DTNN: `<cdtnn-shell-sidebar>` của `@cdtnn-core/ui` + header profile của app.
 * Sidebar lấy TRỌN từ `GET /menu-item/sidebar` (MENU_ITEM + cây báo cáo, BE lọc quyền) — không còn menu tĩnh.
 */
@Component({
  selector: 'dtnn-layout',
  standalone: true,
  imports: [
    RouterOutlet,
    CdtnnShellSidebarComponent,
    DtnnShellProfileHeaderComponent,
  ],
  templateUrl: './dtnn-layout.component.html',
  styleUrl: './dtnn-layout.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class DtnnLayoutComponent {
  private readonly tokenService = inject(TokenService);
  private readonly authService = inject(AuthService);

  /** Thư viện chỉ phát sự kiện; gọi API đăng xuất là việc của app. */
  protected onLogout(): void {
    this.authService.logout().subscribe({
      next: () => this.tokenService.logout(),
      error: () => this.tokenService.logout(),
    });
  }

  /** Bắt sự kiện click vào mục menu cấp 1 dạng leaf trên shell sidebar. */
  @HostListener('document:click', ['$event'])
  protected onDocumentClick(event: MouseEvent): void {
    const target = event.target as HTMLElement | null;
    if (!target) {
      return;
    }

    // 1. Mục cấp 1 của cdtnn-shell-sidebar
    const grp = target.closest('.grp') as HTMLElement | null;
    if (grp) {
      const allGrps = Array.from(grp.parentElement?.querySelectorAll(':scope > .grp') || []);
      const index = allGrps.indexOf(grp);
      if (index >= 0 && index < this.items().length) {
        const item = this.items()[index];
        // Chỉ xử lý nếu mục cấp 1 này là leaf item (không có con) và có routerLink
        if ((!item.items || item.items.length === 0) && item.routerLink) {
          event.preventDefault();
          this.handleActiveItem(item);
          return;
        }
      }
    }

    // 2. Bấm đúng thẻ <a> của nhóm cấp 1 — khớp theo nhãn
    const anchor = target.closest('.grp > a') as HTMLElement | null;
    if (anchor) {
      const text = (anchor.textContent || '').trim();
      const matched = this.items().find(
        (it) => (!it.items || it.items.length === 0) && it.routerLink && it.label && text.includes(it.label.trim()),
      );
      if (matched?.routerLink) {
        this.handleActiveItem(matched);
      }
    }
  }

  private readonly router = inject(Router);
  private readonly sidebarMenuService = inject(SidebarMenuService);

  /** Rỗng tới khi `/menu-item/sidebar` về — từ 26/10 không còn menu tĩnh nào (hanx chốt). */
  readonly items = signal<MenuItemPanel[]>([]);

  constructor() {
    // Đồng bộ highlight theo URL: mở trực tiếp link/bookmark hoặc F5 thì chưa có click nào, không
    // đồng bộ thì sidebar sáng sai mục. Subscribe trong constructor bắt được cả lần điều hướng đầu
    // (router activate component TRƯỚC khi phát NavigationEnd).
    this.router.events
      .pipe(
        filter((e): e is NavigationEnd => e instanceof NavigationEnd),
        takeUntilDestroyed(),
      )
      .subscribe((e) => this.syncActiveFromUrl(e.urlAfterRedirects));

    this.loadSidebar();
  }

  /**
   * Nạp TOÀN BỘ sidebar (cây `MENU_ITEM` + cây báo cáo, BE đã gộp và lọc quyền — xem `sidebar-menu.util.ts`).
   *
   * ⚠️ Phải `syncActiveFromUrl` SAU khi có cây: `NavigationEnd` đầu tiên thường tới trước API, sync lúc đó
   * gặp cây rỗng ⇒ mở thẳng link/F5 sẽ KHÔNG sáng mục nào và không có lỗi gì để lần ra.
   */
  private loadSidebar(): void {
    this.sidebarMenuService
      .load()
      // Gọi từ constructor nên vẫn trong injection context -> không cần truyền DestroyRef.
      .pipe(takeUntilDestroyed())

      .subscribe((nodes) => {
        this.items.set(toSidebarItems(nodes));

        this.bindCommands(this.items());
        this.syncActiveFromUrl(this.router.url);
      });
  }

  /** Gán command cho các leaf item có routerLink để luôn điều hướng khi bấm mục menu */
  private bindCommands(items: MenuItem[]): void {
    for (const item of items) {
      if (!item.items?.length && item.routerLink) {
        item.command = (): void => {
          this.handleActiveItem(item);
        };
      }
      if (item.items?.length) {
        this.bindCommands(item.items);
      }
    }
  }

  /** Bấm menu: đánh dấu active rồi điều hướng. Giữ nguyên thứ tự của đối tác. */
  handleActiveItem(item: MenuItem): void {
    this.markActive(item);
    if (!item.items?.length && item.routerLink) {
      const url = typeof item.routerLink === 'string' ? item.routerLink : (item.routerLink as string[]).join('/');
      this.router.navigateByUrl(url).then((navigated) => {
        if (!navigated) {
          this.router.navigate([url]);
        }
      }).catch(() => {
        this.router.navigate([url]);
      });
    }
  }

  private syncActiveFromUrl(url: string): void {
    // Bỏ query/fragment: designer deep-link `?mode=create&id=…` vẫn phải sáng mục "Thiết kế quy trình".
    const path = url.split(/[?#]/)[0];
    const chain = this.findLeafChain(this.items(), path);
    if (!chain.length) {
      this.clearHomeActive();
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
   * Đệ quy theo chiều sâu chứ không cố định 2 cấp: cây `MENU_ITEM` đã sâu 3 cấp và còn có thể
   * sâu hơn. Cần cả đường vì caller phải mở từng cấp cha một.
   *
   * ⚠️ Lấy leaf khớp DÀI NHẤT, không phải leaf khớp ĐẦU TIÊN. Từ 16/09 menu mang cả
   * `/report/viewer` (màn catalog) lẫn `/report/viewer/<mã báo cáo>` (lá từng báo cáo) — lấy cái
   * đầu tiên thì `/report/viewer` nuốt sạch highlight của mọi lá báo cáo, sidebar sáng nhầm mục mà
   * **không có lỗi gì**.
   *
   * Vẫn khớp theo TIỀN TỐ chứ không khớp khít, để trang chi tiết `/x/:id` sau này còn sáng được
   * mục danh sách của nó. Nhưng tiền tố phải dừng đúng ở ranh giới `/`, kẻo `/report/viewer` khớp
   * nhầm sang một route `/report/viewer-abc` nào đó.
   */
  private findLeafChain(items: MenuItem[], path: string): MenuItem[] {
    let best: MenuItem[] = [];
    let bestLength = -1;

    for (const item of items) {
      if (item.items?.length) {
        const sub = this.findLeafChain(item.items, path);
        const subLink = (sub.at(-1)?.routerLink as string | undefined) ?? null;
        if (subLink !== null && subLink.length > bestLength) {
          bestLength = subLink.length;
          best = [item, ...sub];
        }
        continue;
      }
      if (
        typeof item.routerLink === 'string' &&
        DtnnLayoutComponent.matchesLeaf(path, item.routerLink) &&
        item.routerLink.length > bestLength
      ) {
        bestLength = item.routerLink.length;
        best = [item];
      }
    }

    return best;
  }

  /**
   * URL không khớp mục menu nào thì cố ý GIỮ highlight cũ (mở chi tiết từ danh sách vẫn sáng mục danh sách) — trừ
   * "Việc của tôi": bấm thẻ việc mở chứng từ/báo cáo ở phân hệ khác, để sáng trang chủ là chỉ sai chỗ.
   */
  private clearHomeActive(): void {
    const home = this.items().find((m) => m.routerLink === '/') as (MenuItem & { active?: boolean }) | undefined;
    if (home?.active) {
      home.active = false;
      this.items.set([...this.items()]);
    }
  }

  /**
   * `path` nằm trong nhánh `link`: trùng khít, hoặc là route con (ranh giới đúng ở dấu `/`).
   * Trang chủ `/` chỉ khớp KHÍT — khớp tiền tố thì mọi URL đều là "con" của `/`, màn không có mục menu
   * (vd `/document-dynamic/import/535`) sẽ sáng nhầm "Việc của tôi".
   */
  private static matchesLeaf(path: string, link: string): boolean {
    if (link === '/') {
      return path === '/' || path === '';
    }
    return path === link || path.startsWith(link.endsWith('/') ? link : `${link}/`);
  }

  /**
   * `MenuPanelUtil` sửa thẳng vào object item chứ không trả về cây mới, nên signal không tự phát
   * tín hiệu. Component lại là OnPush → phải set lại bằng mảng có reference mới để view vẽ lại.
   */
  private markActive(item: MenuItem): void {
    const tree = this.items();
    if (item.items?.length) {
      MenuPanelUtil.handleActiveItemWithSingleChoose(item, tree);
    } else {
      // Dọn active cũ trên mọi nhánh
      const clearActive = (list: MenuItem[]): void => {
        for (const m of list) {
          (m as MenuItem & { active?: boolean }).active = false;
          if (m.items?.length) {
            clearActive(m.items);
          }
        }
      };
      clearActive(tree);
      (item as MenuItem & { active?: boolean }).active = true;
      const parent = MenuPanelUtil.findRootActive(item, tree);
      if (parent) {
        (parent as MenuItem & { choosed?: boolean }).choosed = true;
      }
    }
    this.items.set([...tree]);
  }
}
