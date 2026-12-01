import { HttpContext, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { TranslateService } from '@ngx-translate/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { shareReplay } from 'rxjs/operators';
import { PERMISSION_CONFIG_REQUEST_ID, PERMISSION_RULE_DEFAULT_SORT } from '../constants/permission-config.const';
import type {
  EntityColumnMetadata,
  PermissionRule,
  PermissionRulePageResponse,
  PermissionRuleRequest,
  PermissionRuleSearchParams,
} from '../dto/permission-rule.dto';

const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim();
  return s.length ? s : undefined;
};

/**
 * Service quản lý Rule
 */
@Injectable({ providedIn: 'root' })
export class PermissionRuleService {
  private readonly http = inject(AppHttpApiService);
  private readonly translate = inject(TranslateService);

  private localeHeaders(): { headers: HttpHeaders } {
    return { headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }) };
  }

  // Cache danh sách bảng
  private readonly entities$ = this.http
    .get<string[]>(null, apiDtnn.dataPermissionRule.entityTables, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_ENTITIES),
    })
    .pipe(shareReplay({ bufferSize: 1, refCount: true }));

  /**
   * Tìm kiếm rule
   */
  search(params: PermissionRuleSearchParams): Observable<PermissionRulePageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        entityName: norm(params.entityName),
        status: params.status ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || PERMISSION_RULE_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || PERMISSION_RULE_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<PermissionRulePageResponse, typeof body>(null, body, apiDtnn.dataPermissionRule.search, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_SEARCH),
    });
  }

  /**
   * Lấy chi tiết rule
   */
  getById(id: number): Observable<PermissionRule> {
    return this.http.get<PermissionRule>(null, apiDtnn.dataPermissionRule.byId, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_SEARCH),
      id,
    });
  }

  /**
   * Tạo rule mới
   */
  create(data: PermissionRuleRequest): Observable<PermissionRule> {
    return this.http.post<PermissionRule, PermissionRuleRequest>(null, data, apiDtnn.dataPermissionRule.create, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_CREATE),
    });
  }

  /**
   * Cập nhật rule
   */
  update(id: number, data: PermissionRuleRequest): Observable<PermissionRule> {
    const payload = { ...data, id }; // Thêm id vào body
    return this.http.put<PermissionRule, PermissionRuleRequest>(null, payload, apiDtnn.dataPermissionRule.update, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_UPDATE),
    });
  }

  /**
   * Xóa rule
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.dataPermissionRule.delete, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_DELETE),
      id,
    });
  }

  /**
   * Bật/tắt rule
   */
  toggleStatus(id: number): Observable<PermissionRule> {
    return this.http.put<PermissionRule, undefined>(null, undefined, apiDtnn.dataPermissionRule.toggleStatus, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_TOGGLE),
      id,
    });
  }

  /**
   * Lấy danh sách bảng (entity tables) - cache
   */
  getEntityTables(): Observable<string[]> {
    return this.entities$;
  }

  /**
   * Lấy danh sách cột của 1 bảng
   */
  getEntityColumns(entityName: string): Observable<EntityColumnMetadata[]> {
    return this.http.get<EntityColumnMetadata[]>(null, apiDtnn.dataPermissionRule.entityColumns, {
      ...this.localeHeaders(),
      context: new HttpContext().set(HttpApiService.REQUEST_ID, PERMISSION_CONFIG_REQUEST_ID.RULE_COLUMNS),
      entityName,
    });
  }
}
