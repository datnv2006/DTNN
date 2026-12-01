import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { Observable } from 'rxjs';
import { AP_DOMAIN_REQUEST_ID, AP_DOMAIN_TIE_BREAK_SORT } from '../constants/ap-domain.const';
import { ApDomain, ApDomainPageResponse, ApDomainRequest, ApDomainSearchParams } from '../dto/ap-domain.dto';

/**
 * Chuẩn hoá text trước khi gửi API (Rule §11.4): trim 2 đầu + gộp khoảng trắng giữa.
 * Trả `undefined` cho chuỗi rỗng để không gửi điều kiện lọc trống lên backend.
 */
const normalizeText = (value?: string | null): string | undefined => {
  const cleaned = (value ?? '').trim().replace(/\s+/g, ' ');
  return cleaned.length ? cleaned : undefined;
};

/**
 * Chuẩn hoá trường KHOÁ (`type` / `code`).
 *
 * ⚠️ Rule §11.4 yêu cầu trường mã tự `toUpperCase()` và chỉ nhận `[A-Z0-9_-]`. **Cố ý KHÔNG áp
 * cho `AP_DOMAIN`**: cặp `(TYPE, CODE)` ở đây là khoá **tham chiếu mềm** mà các bảng nghiệp vụ
 * khác trỏ vào (`database-design.md` §2 · §6.2), và dữ liệu đang chạy có `TYPE` lẫn hoa-thường
 * (`Approver_DG`) cùng `CODE` chữ thường (`admin`). `ApDomainRepository
 * .findByTypeAndStatusOrderByCodeAsc` khớp **CHÍNH XÁC** chuỗi type, nên tự viết hoa là làm
 * combobox của các màn khác trả về rỗng — vỡ im lặng, không có lỗi nào hiện ra.
 *
 * Chỉ trim + gộp khoảng trắng. Muốn siết về `[A-Z0-9_-]` thì phải migrate dữ liệu cũ trước.
 */
const normalizeKey = (value?: string | null): string => (value ?? '').trim().replace(/\s+/g, ' ');

@Injectable({
  providedIn: 'root',
})
export class ApDomainService {
  private readonly http = inject(AppHttpApiService);

  search(params: ApDomainSearchParams): Observable<ApDomainPageResponse> {
    const body = {
      filter: {
        // Tìm nhanh — backend quét GỘP 4 cột type/code/name/value (ApDomainSpecification.hasKeyword).
        keyword: normalizeText(params.keyword),
        type: normalizeText(params.type),
        code: normalizeText(params.code),
        name: normalizeText(params.name),
        status: params.status,
      },
      pagination: { page: params.page, size: params.pageSize },
      sorts: [
        { field: params.sortField || 'createdAt', direction: (params.sortDirection || 'DESC').toUpperCase() },
        // Khoá phụ: CREATED_AT chỉ tới giây, thiếu tie-break là lật trang bị trùng/thiếu dòng.
        { field: AP_DOMAIN_TIE_BREAK_SORT.field, direction: AP_DOMAIN_TIE_BREAK_SORT.direction },
      ],
    };
    return this.http.post<ApDomainPageResponse, typeof body>(null, body, apiDtnn.apDomain.search, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AP_DOMAIN_REQUEST_ID.SEARCH),
    });
  }

  create(data: ApDomainRequest): Observable<ApDomain> {
    return this.http.post<ApDomain, ApDomainRequest>(null, this.toPayload(data), apiDtnn.apDomain.create, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AP_DOMAIN_REQUEST_ID.CREATE),
    });
  }

  update(data: ApDomainRequest): Observable<ApDomain> {
    return this.http.put<ApDomain, ApDomainRequest>(null, this.toPayload(data), apiDtnn.apDomain.update, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AP_DOMAIN_REQUEST_ID.UPDATE),
    });
  }

  /**
   * Xoá **mềm** (Rule §11.13): backend `ApDomainServiceImpl.deleteApDomain` không xoá dòng, nó set
   * `STATUS = 0` + ghi `UPDATED_BY`/`UPDATED_AT`. Bản ghi vẫn hiện trong danh sách với badge
   * *Hết hiệu lực*.
   */
  delete(id: number): Observable<void> {
    return this.http.delete<void>(null, apiDtnn.apDomain.delete, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AP_DOMAIN_REQUEST_ID.DELETE),
      id,
    });
  }

  getByTypeActive(type: string): Observable<ApDomain[]> {
    return this.http.get<ApDomain[]>(null, apiDtnn.apDomain.byTypeActive, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AP_DOMAIN_REQUEST_ID.BY_TYPE_ACTIVE),
      type,
    });
  }

  /** Chuẩn hoá ở TẦNG SERVICE — biên vào/ra (Rule §11.2 · §11.4), không rải trong component. */
  private toPayload(data: ApDomainRequest): ApDomainRequest {
    return {
      ...data,
      type: normalizeKey(data.type),
      code: normalizeKey(data.code),
      name: normalizeText(data.name) ?? '',
      value: normalizeText(data.value),
    };
  }
}
