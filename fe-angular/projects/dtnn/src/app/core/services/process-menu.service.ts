import { HttpContext } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import type { MenuItem } from '@features/menu-item/dto/menu-item.dto';
import { catchError, forkJoin, map, Observable, of, shareReplay, switchMap, tap } from 'rxjs';
import { apiDtnn } from '../api.dtnn.const';
import { AppHttpApiService } from '../http-api.service';
import { type ProcessDirection, ProcessOptionService } from './process-option.service';

const REQUEST_ID = 'PROCESS_MENU_TREE';

/** Route của lá menu động — người chốt 29/09: đường dẫn lấy theo `MENU_CODE`, không đọc `ROUTE`. */
export const processMenuRoute = (menuCode: string): string => `/document-dynamic/menu/${menuCode}`;

/**
 * Cây menu động nhập/xuất (`MENU_ITEM` + `MENU_ITEM_PROCESS`), nạp từ `GET /menu-item/tree`.
 *
 * <p>Nạp MỘT lần cho cả phiên (đổi cấu hình menu xong phải F5), gọi hỏng thì trả cây rỗng.</p>
 *
 * <p>Từ 26/10 chỉ màn `document-dynamic` dùng (đọc tổ hợp Loại hàng × Hình thức của mục đang mở) — sidebar
 * lấy từ `SidebarMenuService` (`/menu-item/sidebar`). `shareReplay` giữ nhiều chỗ gọi cùng lúc chỉ đi mạng 1 lần.</p>
 */
@Injectable({ providedIn: 'root' })
export class ProcessMenuService {
  private readonly http = inject(AppHttpApiService);
  private readonly processOptions = inject(ProcessOptionService);

  private readonly tree = signal<MenuItem[]>([]);
  private request$?: Observable<MenuItem[]>;

  readonly menuTree = this.tree.asReadonly();

  load(): Observable<MenuItem[]> {
    this.request$ ??= this.http
      .get<MenuItem[]>(null, apiDtnn.menuItem.tree, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID),
      })
      .pipe(
        map((nodes) => nodes ?? []),
        catchError(() => {
          // Không cache lần hỏng (token hết hạn, 5xx thoáng qua) — lần gọi sau thử lại.
          this.request$ = undefined;
          return of([] as MenuItem[]);
        }),
        tap((nodes) => this.tree.set(nodes)),
        shareReplay(1),
      );
    return this.request$;
  }

  /** Tìm mục (gốc hoặc con cháu) theo mã, không phân biệt hoa thường. */
  findByCode(code: string): MenuItem | null {
    const target = code.toUpperCase();
    const search = (items: MenuItem[]): MenuItem | null => {
      for (const item of items) {
        if (item.code?.toUpperCase() === target) {
          return item;
        }
        if (item.children?.length) {
          const found = search(item.children);
          if (found) {
            return found;
          }
        }
      }
      return null;
    };
    return search(this.tree());
  }

  /**
   * Mục menu quy trình mặc định của một chiều — cho route cũ `/document-dynamic/{import|export}` (link thông báo,
   * Việc của tôi) không mang mã menu: lá ĐẦU TIÊN theo thứ tự cây có tổ hợp quy trình đang hiệu lực và phân hệ mang
   * đúng chiều (AP_DOMAIN `MODULE_CODE`.VALUE). Không có ⇒ `null`.
   */
  defaultMenuCode(direction: ProcessDirection): Observable<string | null> {
    return this.load().pipe(
      switchMap((tree) => {
        const leaves = processLeaves(tree);
        if (!leaves.length) {
          return of(null);
        }
        return forkJoin(leaves.map((m) => this.processOptions.moduleDirection(m.moduleCode))).pipe(
          map((dirs) => leaves.find((_, i) => dirs[i] === direction)?.code ?? null),
        );
      }),
    );
  }
}

/** Các mục đang hiện có ít nhất một tổ hợp quy trình còn hiệu lực, theo thứ tự duyệt sâu của cây. */
function processLeaves(items: MenuItem[]): MenuItem[] {
  const out: MenuItem[] = [];
  const walk = (list: MenuItem[]): void => {
    for (const item of list) {
      if (item.status !== 0 && (item.procs ?? []).some((p) => p.status !== 0)) {
        out.push(item);
      }
      walk(item.children ?? []);
    }
  };
  walk(items);
  return out;
}
