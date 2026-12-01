import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { apiDtnn } from '@core/api.dtnn.const';
import { MENU_ITEM_REQUEST_ID } from '../constants/menu-item.const';
import type {
  MenuItem,
  MenuItemPageResponse,
  MenuItemSearchParams,
  MenuItemSummary,
} from '../dto/menu-item.dto';

@Injectable({ providedIn: 'root' })
export class MenuItemService {
  private readonly http = inject(AppHttpApiService);

  search(params: MenuItemSearchParams): Observable<MenuItemPageResponse> {
    const body = {
      filter: {
        ...(params.keyword ? { keyword: params.keyword } : {}),
        ...(params.code ? { code: params.code } : {}),
        ...(params.label ? { label: params.label } : {}),
        ...(params.moduleCode ? { moduleCode: params.moduleCode } : {}),
        ...(params.parentCode ? { parentCode: params.parentCode } : {}),
        ...(params.status !== null && params.status !== undefined ? { status: params.status } : {}),
        ...(params.rootOnly !== null && params.rootOnly !== undefined ? { rootOnly: params.rootOnly } : {}),
      },
      pagination: {
        page: params.page,
        size: params.pageSize,
      },
      sorts: [
        {
          field: params.sortField || 'sortOrder',
          direction: (params.sortDirection || 'ASC').toUpperCase(),
        },
      ],
    };

    return this.http.post<MenuItemPageResponse, typeof body>(null, body, apiDtnn.menuItem.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.SEARCH),
    });
  }

  getById(id: number): Observable<MenuItem> {
    return this.http.get<MenuItem>(null, apiDtnn.menuItem.byId, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.BY_ID),
      id,
    });
  }

  create(data: Partial<MenuItem>): Observable<MenuItem> {
    return this.http.post<MenuItem, Partial<MenuItem>>(null, data, apiDtnn.menuItem.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.CREATE),
    });
  }

  update(data: Partial<MenuItem>): Observable<MenuItem> {
    return this.http.put<MenuItem, Partial<MenuItem>>(null, data, apiDtnn.menuItem.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.UPDATE),
    });
  }

  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.menuItem.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.DELETE),
      id,
    });
  }

  getRootGroups(): Observable<MenuItem[]> {
    return this.http.get<MenuItem[]>(null, apiDtnn.menuItem.roots, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.ROOTS),
    });
  }

  /** Mục làm nhóm cha được — gồm cả nhóm cấp 2 như "Lưu kho". */
  getParentOptions(): Observable<MenuItem[]> {
    return this.http.get<MenuItem[]>(null, apiDtnn.menuItem.parentOptions, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, 'MENU_ITEM_PARENT_OPTIONS'),
    });
  }

  getSummary(): Observable<MenuItemSummary> {
    return this.http.get<MenuItemSummary>(null, apiDtnn.menuItem.summary, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, MENU_ITEM_REQUEST_ID.SUMMARY),
    });
  }
}
