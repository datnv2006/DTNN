import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { catchError, map, Observable, of } from 'rxjs';
import { apiDtnn } from '../api.dtnn.const';
import { AppHttpApiService } from '../http-api.service';

const REQUEST_ID = 'SIDEBAR_MENU';

/**
 * Node của `GET /menu-item/sidebar` (category-service): mục `MENU_ITEM` (`MENU`) hoặc nhóm/báo cáo của
 * report-service (`REPORT_GROUP` / `REPORT`). Node `REPORT` không có `route` — FE tự dựng đường dẫn báo cáo.
 */
export interface SidebarMenuNode {
  type: 'MENU' | 'REPORT_GROUP' | 'REPORT';
  code: string;
  label: string;
  icon?: string | null;
  route?: string | null;
  children?: SidebarMenuNode[];
}

/**
 * Toàn bộ sidebar app DTNN — từ 26/10 KHÔNG còn menu tĩnh ở FE (hanx chốt). BE gộp cây `MENU_ITEM` với
 * cây báo cáo và lọc quyền một chỗ, FE chỉ vẽ.
 *
 * Gọi hỏng thì trả `[]` ⇒ sidebar trống (không còn nhóm tĩnh nào để dự phòng). Nạp một lần mỗi lần
 * dựng layout: đổi cấu hình menu / báo cáo xong phải F5.
 */
@Injectable({ providedIn: 'root' })
export class SidebarMenuService {
  private readonly http = inject(AppHttpApiService);

  load(): Observable<SidebarMenuNode[]> {
    return this.http
      .get<SidebarMenuNode[]>(null, apiDtnn.menuItem.sidebar, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REQUEST_ID),
      })
      .pipe(
        map((nodes) => nodes ?? []),
        catchError(() => of([] as SidebarMenuNode[])),
      );
  }
}
