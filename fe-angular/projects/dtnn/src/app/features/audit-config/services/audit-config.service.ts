import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiLog } from '@core/api.log.const';
import { AppHttpApiService } from '@core/http-api.service';
import type { Observable } from 'rxjs';
import { shareReplay } from 'rxjs/operators';
import { AUDIT_CONFIG_DEFAULT_SORT, AUDIT_CONFIG_REQUEST_ID } from '../constants/audit-config.const';
import type {
  AuditConfig,
  AuditConfigPageResponse,
  AuditConfigRequest,
  AuditConfigSearchParams,
} from '../dto/audit-config.dto';

const norm = (v?: string | null): string | undefined => {
  const s = (v ?? '').trim();
  return s.length ? s : undefined;
};

/**
 * Tầng HTTP thuần.
 * @param http Http api service.
 */
@Injectable({ providedIn: 'root' })
export class AuditConfigService {
  private readonly http = inject(AppHttpApiService);

  private readonly tables$ = this.http
    .get<string[]>(null, apiLog.auditConfig.tables, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.TABLES),
    })
    .pipe(shareReplay({ bufferSize: 1, refCount: true }));

  search(params: AuditConfigSearchParams): Observable<AuditConfigPageResponse> {
    const body = {
      filter: {
        keyword: norm(params.keyword),
        enabled: params.enabled ?? undefined,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        {
          field: params.sortField || AUDIT_CONFIG_DEFAULT_SORT.sortField,
          direction: (params.sortDirection || AUDIT_CONFIG_DEFAULT_SORT.sortDirection).toUpperCase(),
        },
      ],
    };
    return this.http.post<AuditConfigPageResponse, typeof body>(null, body, apiLog.auditConfig.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.SEARCH),
    });
  }

  /** Thêm mới — `/save` là upsert theo `entityName` (chưa có id nên không dùng `/update/{id}`). */
  create(data: AuditConfigRequest): Observable<AuditConfig> {
    return this.http.post<AuditConfig, AuditConfigRequest>(null, data, apiLog.auditConfig.save, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.CREATE),
    });
  }

  /** Sửa 1 dòng đã biết id — `data` PHẢI đủ 4 cờ, xem cảnh báo ở `AuditConfigRequest`. */
  update(id: number, data: AuditConfigRequest): Observable<AuditConfig> {
    return this.http.put<AuditConfig, AuditConfigRequest>(null, data, apiLog.auditConfig.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.UPDATE),
      id,
    });
  }

  /** Xoá HẲN (hard delete) — entity này ngừng ghi vết ngay sau khi cache được nạp lại. */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiLog.auditConfig.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.DELETE),
      id,
    });
  }

  /**
   * Bật/tắt nhanh công tắc TỔNG — endpoint riêng, chỉ đảo `enabled` tại đúng bản ghi trong DB,
   * an toàn để gọi với payload rỗng (không đụng `logInsert/logUpdate/logDelete` như `/update/{id}`).
   * @param id ID của bản ghi.
   */
  toggleEnabled(id: number): Observable<AuditConfig> {
    return this.http.put<AuditConfig, undefined>(null, undefined, apiLog.auditConfig.toggle, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.TOGGLE),
      id,
    });
  }

  /** Tên bảng trong schema Oracle — đổ vào select box `tableName` khi thêm/sửa.
   * Cache trong service (see {@link tables$}) — gọi nhiều lần chỉ phát 1 HTTP request.
   * @returns Danh sách tên bảng.
   */
  getTables(): Observable<string[]> {
    return this.tables$;
  }

  /** Nạp lại Redis SET `audit:enabled` từ Oracle — lối thoát thủ công khi cache lệch dữ liệu.
   * @returns Observable void.
   */
  refreshCache(): Observable<void> {
    return this.http.put<void, undefined>(null, undefined, apiLog.auditConfig.refreshCache, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.REFRESH_CACHE),
    });
  }

  /**
   * Bật/tắt nhiều bản ghi cùng lúc (batch).
   * @param ids Mảng ID cần bật/tắt.
   * @param enabled true = bật (enabled='Y', logInsert/Update/Delete='Y'), false = tắt (enabled='N').
   * @returns Observable danh sách bản ghi đã cập nhật.
   */
  bulkUpdate(ids: number[], enabled: boolean): Observable<AuditConfig[]> {
    return this.http.post<AuditConfig[], { ids: number[]; enabled: boolean }>(
      null,
      { ids, enabled },
      apiLog.auditConfig.bulkUpdate,
      {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, AUDIT_CONFIG_REQUEST_ID.BULK_UPDATE),
      },
    );
  }
}
