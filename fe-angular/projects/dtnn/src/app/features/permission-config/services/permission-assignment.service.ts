import { HttpContext, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { TranslateService } from '@ngx-translate/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { map } from 'rxjs/operators';
import { PERMISSION_ASSIGNMENT_DEFAULT_SORT, PERMISSION_CONFIG_REQUEST_ID } from '../constants/permission-config.const';
import type {
  GroupOption,
  PermissionAssignment,
  PermissionAssignmentPageResponse,
  PermissionAssignmentRequest,
  PermissionAssignmentSearchParams,
  RuleOption,
  UserOption,
} from '../dto/permission-assignment.dto';

const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim();
  return s.length ? s : undefined;
};

/**
 * Service quản lý Assignment
 */
@Injectable({ providedIn: 'root' })
export class PermissionAssignmentService {
  private readonly http = inject(AppHttpApiService);
  private readonly translate = inject(TranslateService);

  private localeHeaders(): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }) };
  }

  /**
   * Tìm kiếm assignment
   */
  search(params: PermissionAssignmentSearchParams): Observable<PermissionAssignmentPageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        subjectType: params.subjectType ?? undefined,
        entityName: norm(params.entityName),
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || PERMISSION_ASSIGNMENT_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || PERMISSION_ASSIGNMENT_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<PermissionAssignmentPageResponse, typeof body>(null, body, apiDtnn.dataPermissionAssignment.search, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_SEARCH),
    });
  }

  /**
   * Lấy chi tiết assignment
   */
  getById(id: number): Observable<PermissionAssignment> {
    return this.http.get<PermissionAssignment>(null, apiDtnn.dataPermissionAssignment.byId, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_SEARCH),
      id,
    });
  }

  /**
   * Tạo assignment mới
   */
  create(data: PermissionAssignmentRequest): Observable<PermissionAssignment> {
    return this.http.post<PermissionAssignment, PermissionAssignmentRequest>(null, data, apiDtnn.dataPermissionAssignment.create, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_CREATE),
    });
  }

  /**
   * Cập nhật assignment
   */
  update(id: number, data: PermissionAssignmentRequest): Observable<PermissionAssignment> {
    const payload = { ...data, id }; // Thêm id vào body
    return this.http.put<PermissionAssignment, PermissionAssignmentRequest>(null, payload, apiDtnn.dataPermissionAssignment.update, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_UPDATE),
    });
  }

  /**
   * Xóa assignment
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.dataPermissionAssignment.delete, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_DELETE),
      id,
    });
  }

  /**
   * Bật/tắt assignment
   */
  toggleStatus(id: number): Observable<PermissionAssignment> {
    return this.http.put<PermissionAssignment, undefined>(null, undefined, apiDtnn.dataPermissionAssignment.toggleStatus, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_TOGGLE),
      id,
    });
  }

  /**
   * Lấy danh sách nhóm (cho dropdown)
   */
  getAvailableGroups(): Observable<GroupOption[]> {
    return this.http.get<GroupOption[]>(null, apiDtnn.dataPermissionAssignment.availableGroups, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_GROUPS),
    });
  }

  /**
   * Tìm kiếm user (cho dropdown) — POST /app-user/search (V_APP_USER), không phải GET /users/search.
   */
  searchUsers(keyword: string): Observable<UserOption[]> {
    const body = {
      filter: { keyword },
      pagination: { page: 0, size: 20 },
    };
    return this.http
      .post<{ content: UserOption[] }, typeof body>(null, body, '/admin/api/app-user/search', {
        ...this.localeHeaders(),
        context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_USERS),
      })
      .pipe(map((res) => res.content));
  }

  /**
   * Lấy danh sách rule của 1 bảng (cho dropdown)
   */
  getRulesByEntity(entityName: string): Observable<RuleOption[]> {
    return this.http.get<RuleOption[]>(null, apiDtnn.dataPermissionRule.byEntity, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.ASSIGNMENT_RULES),
      entityName,
    });
  }
}
