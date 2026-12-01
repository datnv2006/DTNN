import { HttpContext } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable, catchError, map, of, shareReplay } from 'rxjs';
import { SelectOption } from '../dto/report-shared.dto';

/** Một dòng `AP_DOMAIN` như API danh mục trả về. */
interface ApDomainRow {
  code?: string | null;
  name?: string | null;
  value?: string | null;
}

/** Mã request để interceptor chung nhận diện lời gọi danh mục của các màn báo cáo. */
const REPORT_AP_DOMAIN_REQUEST_ID = 'REPORT_AP_DOMAIN';

/**
 * Danh mục dùng chung (`AP_DOMAIN`) cho các màn báo cáo: lựa chọn có `value` = `CODE`, `label` = `NAME`.
 *
 * Khai ở `providers` của route màn dùng nó (như các service của màn), nên cache chỉ sống trong một lần vào màn.
 */
@Injectable()
export class ReportDomainOptionService {
  private readonly http = inject(AppHttpApiService);
  /** Cache theo loại, trạng thái và thứ tự sắp xếp. */
  private readonly cache = new Map<string, Observable<SelectOption<string>[]>>();

  /**
   * Các mã đang hiệu lực của `type`. Danh mục rỗng hoặc lỗi thì trả `fallback` — `fallback` phải dùng cùng bộ mã
   * với dữ liệu đang lưu. `sortByValueAscending` = sắp theo cột `VALUE` tăng dần (vd Đợt nhập theo BA).
   */
  domainOptions(
    type: string,
    fallback: SelectOption<string>[],
    sortByValueAscending = false,
  ): Observable<SelectOption<string>[]> {
    return this.read(type, apiDtnn.apDomain.byTypeActive, undefined, fallback, sortByValueAscending);
  }

  /** Các mã của `type` theo một trạng thái — dùng tra tên của mã đã ngừng hiệu lực trên bản đã lưu. */
  domainOptionsByStatus(
    type: string,
    status: number,
    sortByValueAscending = false,
  ): Observable<SelectOption<string>[]> {
    return this.read(type, apiDtnn.apDomain.byType, status, [], sortByValueAscending);
  }

  /** Bỏ cache của một loại danh mục để lần đọc sau lấy tên / mã mới nhất. */
  refreshDomainOptions(type: string): void {
    for (const key of this.cache.keys()) {
      if (key.startsWith(`${type}|`)) {
        this.cache.delete(key);
      }
    }
  }

  /** Gọi API danh mục một lần cho mỗi khóa cache; lỗi hoặc rỗng thì trả `fallback`. */
  private read(
    type: string,
    url: string,
    status: number | undefined,
    fallback: SelectOption<string>[],
    sortByValueAscending: boolean,
  ): Observable<SelectOption<string>[]> {
    const cacheKey = `${type}|${status === undefined ? 'active' : status}|${sortByValueAscending}`;
    const cached = this.cache.get(cacheKey);
    if (cached) {
      return cached;
    }
    const request = this.http
      .get<ApDomainRow[]>(null, url, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, REPORT_AP_DOMAIN_REQUEST_ID),
        type,
        ...(status === undefined ? {} : { status }),
      })
      .pipe(
        map((rows) => this.toOptions(rows ?? [], sortByValueAscending)),
        map((options) => (options.length ? options : fallback)),
        catchError(() => of(fallback)),
        shareReplay({ bufferSize: 1, refCount: false }),
      );
    this.cache.set(cacheKey, request);
    return request;
  }

  /** Bỏ dòng không có mã, sắp theo `VALUE` nếu cần (cùng `VALUE` thì theo mã), rồi đổi sang lựa chọn. */
  private toOptions(rows: ApDomainRow[], sortByValueAscending: boolean): SelectOption<string>[] {
    const validRows = rows.filter((row) => !!(row.code ?? '').trim());
    if (sortByValueAscending) {
      validRows.sort((left, right) => {
        const byValue = (left.value ?? '').trim().localeCompare((right.value ?? '').trim(), undefined, {
          numeric: true,
          sensitivity: 'base',
        });
        return byValue || (left.code ?? '').localeCompare(right.code ?? '', undefined, { sensitivity: 'base' });
      });
    }
    return validRows.map((row) => ({
      value: (row.code ?? '').trim(),
      label: (row.name ?? row.value ?? row.code ?? '').trim(),
    }));
  }
}
