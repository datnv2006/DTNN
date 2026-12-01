import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import type { Observable } from 'rxjs';
import type {
  PermissionWarehouseNode,
  WarehousePermissionPanel,
  WarehousePermissionUpdate,
  WarehousePermissionUserPage,
} from './warehouse-permission.dto';

@Injectable({ providedIn: 'root' })
export class WarehousePermissionService {
  private readonly http = inject(AppHttpApiService);
  private context(action: string): HttpContext {
    // Màn tự hiện lỗi tại chỗ / toast khi lưu; tránh toast toàn cục bị lặp.
    return new HttpContext()
      .set(HttpApiService.REQUEST_ID, `WAREHOUSE_PERMISSION_${action}`)
      .set(SKIP_ERROR_TOAST, true);
  }
  tree(): Observable<PermissionWarehouseNode[]> {
    return this.http.get<PermissionWarehouseNode[]>(null, apiDtnn.warehousePermission.tree, {
      context: this.context('TREE'),
    });
  }
  panel(id: number): Observable<WarehousePermissionPanel> {
    return this.http.get<WarehousePermissionPanel>(null, apiDtnn.warehousePermission.node, {
      id,
      context: this.context('PANEL'),
    });
  }
  users(keyword: string, page: number): Observable<WarehousePermissionUserPage> {
    return this.http.get<WarehousePermissionUserPage>(null, apiDtnn.warehousePermission.users, {
      params: { keyword, page: String(page), size: '20' },
      context: this.context('USERS'),
    });
  }
  add(id: number, userIds: string[]): Observable<WarehousePermissionPanel> {
    return this.http.post<WarehousePermissionPanel, { userIds: string[] }>(
      null,
      { userIds },
      apiDtnn.warehousePermission.node,
      { id, context: this.context('ADD') },
    );
  }
  update(id: number, data: WarehousePermissionUpdate): Observable<WarehousePermissionPanel> {
    return this.http.put<WarehousePermissionPanel, WarehousePermissionUpdate>(
      null,
      data,
      apiDtnn.warehousePermission.assignment,
      { id, context: this.context('UPDATE') },
    );
  }
  remove(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.warehousePermission.assignment, {
      id,
      context: this.context('REMOVE'),
    });
  }
}
