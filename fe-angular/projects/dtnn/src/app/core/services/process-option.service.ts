import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { GoodsCategoryService } from '@features/category/goods-category/services/goods-category.service';
import { catchError, map, Observable, of, shareReplay } from 'rxjs';
import { apiDtnn } from '../api.dtnn.const';
import { AppHttpApiService } from '../http-api.service';

export interface ProcessOption {
  id?: number;
  value: string;
  label: string;
  /** Chú giải hover (`AP_DOMAIN.DESCRIPTION`) — chỉ Hình thức mới có. */
  hint?: string;
}

/** Nhóm hàng của 1 mục menu: `value` = mã nhóm, `categoryCodes` = các mã `GOODS_CATEGORY` nhóm gom (`AP_DOMAIN.VALUE`, cách nhau dấu phẩy). */
export interface ProcessGroupOption extends ProcessOption {
  categoryCodes: string[];
}

/** Chiều nhập/xuất — giá trị `AP_DOMAIN.VALUE` của TYPE `MODULE_CODE`. */
export type ProcessDirection = 'IMPORT' | 'EXPORT';

/** `AP_DOMAIN` TYPE khai chiều của từng phân hệ (CODE = `MENU_ITEM.MODULE_CODE`, VALUE = `IMPORT`/`EXPORT`). */
const MODULE_DOMAIN_TYPE = 'MODULE_CODE';

interface DomainRow {
  id: number;
  code: string;
  name?: string | null;
  value?: string | null;
  description?: string | null;
}

/**
 * Nguồn các ô chọn của quy trình nhập/xuất, dùng CHUNG cho màn nghiệp vụ (`document-dynamic`) và màn
 * quản trị menu — 2 bên lệch bộ mã là tổ hợp khai ở màn quản trị không bao giờ khớp lựa chọn ở màn
 * nghiệp vụ. Mọi thứ khai trong `AP_DOMAIN` THEO MÃ MENU (hanx chốt 26/10), FE không suy gì từ mã:
 *
 * - Chiều: TYPE `MODULE_CODE`, CODE = mã phân hệ, VALUE = `IMPORT`/`EXPORT` ({@link moduleDirection}).
 * - Loại hàng (nhóm): TYPE `{MENU_CODE}_CATEGORY_CODE` ({@link goodsGroups}); VALUE = các mã `GOODS_CATEGORY` của nhóm.
 * - Hình thức: TYPE `{MENU_CODE}_METHOD_{MÃ NHÓM}` ({@link methodOptions}); DESCRIPTION = chú giải hover.
 *
 * Chưa khai TYPE ⇒ trả `[]` (màn ẩn ô chọn tương ứng). Cache theo phiên theo TYPE; lỗi thì trả rỗng và
 * KHÔNG cache để lần sau gọi lại. `GOODS_CATEGORY` ({@link goodsCategories}) vẫn dùng cho màn Quản lý văn bản.
 */
@Injectable({ providedIn: 'root' })
export class ProcessOptionService {
  private readonly http = inject(AppHttpApiService);
  private readonly goodsCategoryService = inject(GoodsCategoryService);

  private goods$?: Observable<ProcessOption[]>;
  private readonly domains = new Map<string, Observable<DomainRow[]>>();

  goodsCategories(): Observable<ProcessOption[]> {
    this.goods$ ??= this.goodsCategoryService
      .search({ status: 1, page: 1, pageSize: 1000, sortField: 'categoryCode', sortDirection: 'ASC' })
      .pipe(
        map((res) =>
          (res?.content ?? []).map((c) => ({ value: c.categoryCode, label: c.categoryName || c.categoryCode })),
        ),
        catchError(() => {
          this.goods$ = undefined;
          return of([] as ProcessOption[]);
        }),
        shareReplay(1),
      );
    return this.goods$;
  }

  /** Chiều của 1 phân hệ; phân hệ không phải nhập/xuất (không khai, VALUE lạ) trả `null`. */
  moduleDirection(moduleCode?: string | null): Observable<ProcessDirection | null> {
    const code = moduleCode?.trim().toUpperCase();
    if (!code) {
      return of(null);
    }
    return this.domainRows(MODULE_DOMAIN_TYPE).pipe(
      map((rows) => {
        const value = rows.find((r) => r.code?.trim().toUpperCase() === code)?.value?.trim().toUpperCase();
        return value === 'IMPORT' || value === 'EXPORT' ? value : null;
      }),
    );
  }

  /** Nhóm hàng của 1 mục menu (`{menuCode}_CATEGORY_CODE`). Chưa khai ⇒ `[]`. */
  goodsGroups(menuCode?: string | null): Observable<ProcessGroupOption[]> {
    if (!menuCode) {
      return of([]);
    }
    return this.domainRows(`${menuCode}_CATEGORY_CODE`).pipe(
      map((rows) =>
        rows.map((r) => ({
          id: r.id,
          value: r.code,
          label: r.name || r.code,
          categoryCodes: (r.value ?? '')
            .split(',')
            .map((c) => c.trim())
            .filter(Boolean),
        })),
      ),
    );
  }

  /**
   * Hình thức của 1 nhóm hàng trong 1 mục menu (`{menuCode}_METHOD_{groupCode}`); `hint` = DESCRIPTION. Chưa khai ⇒ `[]`.
   * Thứ tự theo `AP_DOMAIN.ID` — thanh HÌNH THỨC của màn nghiệp vụ xếp lại theo `MENU_ITEM_PROCESS.SORT_ORDER`
   * (`sortMethodsByProcs`, `ProcessContextStore`), vì `AP_DOMAIN` không có cột thứ tự.
   */
  methodOptions(menuCode?: string | null, groupCode?: string | null): Observable<ProcessOption[]> {
    if (!menuCode || !groupCode) {
      return of([]);
    }
    return this.domainRows(`${menuCode}_METHOD_${groupCode}`).pipe(
      map((rows) =>
        rows.map((r) => {
          const hint = r.description?.trim();
          return { id: r.id, value: r.code, label: r.name || r.code, ...(hint ? { hint } : {}) };
        }),
      ),
    );
  }

  /** `AP_DOMAIN` đang hiệu lực của 1 TYPE, xếp theo `id`; cache theo TYPE, lỗi thì `[]` và không cache. */
  private domainRows(type: string): Observable<DomainRow[]> {
    let request = this.domains.get(type);
    if (!request) {
      request = this.http
        .get<DomainRow[]>(null, apiDtnn.apDomain.byTypeActive, {
          context: new HttpContext().set(HttpApiService.REQUEST_ID, `PROCESS_OPTION_${type}`),
          type,
        })
        .pipe(
          map((rows) => [...(rows ?? [])].sort((a, b) => (a.id ?? 0) - (b.id ?? 0))),
          catchError(() => {
            this.domains.delete(type);
            return of([] as DomainRow[]);
          }),
          shareReplay(1),
        );
      this.domains.set(type, request);
    }
    return request;
  }
}
