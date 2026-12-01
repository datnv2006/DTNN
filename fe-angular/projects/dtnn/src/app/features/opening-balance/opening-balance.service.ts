import { HttpClient, HttpContext, HttpHeaders } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { apiDtnn } from '@core/api.dtnn.const';
import { AppHttpApiService } from '@core/http-api.service';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { TranslateService } from '@ngx-translate/core';
import { map, type Observable } from 'rxjs';
import type {
  OpeningBalanceLine,
  OpeningBalanceOptions,
  OpeningBalanceSaveRequest,
  OpeningBalanceState,
} from './opening-balance.dto';

/** API Số dư khởi tạo (`/config-engine/api/opening-balance`). */
@Injectable({ providedIn: 'root' })
export class OpeningBalanceService {
  private readonly http = inject(AppHttpApiService);
  private readonly httpClient = inject(HttpClient);
  private readonly translate = inject(TranslateService);

  /**
   * Màn tự hiện lỗi từng dòng (BE trả nhiều lỗi một lần) ⇒ tắt toast lỗi chung ở các lời gọi ghi. `Accept-Language` theo
   * ngôn ngữ GIAO DIỆN (cùng cách `bin-card.service.ts`, PM-747): interceptor vendored không gắn ở request thường nên
   * trình duyệt tiếng Anh sẽ nhận lỗi kiểm tra tiếng Anh.
   */
  private opts(action: string, silent = false) {
    return {
      context: new HttpContext()
        .set(HttpApiService.REQUEST_ID, `OPENING_BALANCE_${action}`)
        .set(SKIP_ERROR_TOAST, silent),
      headers: new HttpHeaders({ 'Accept-Language': this.translate.currentLang || 'vi' }),
    };
  }

  get(): Observable<OpeningBalanceState> {
    return this.http.get<OpeningBalanceState>(null, apiDtnn.openingBalance.root, this.opts('GET'));
  }

  options(): Observable<OpeningBalanceOptions> {
    return this.http.get<OpeningBalanceOptions>(null, apiDtnn.openingBalance.options, this.opts('OPTIONS'));
  }

  save(body: OpeningBalanceSaveRequest): Observable<OpeningBalanceState> {
    return this.http.put<OpeningBalanceState, OpeningBalanceSaveRequest>(
      null,
      body,
      apiDtnn.openingBalance.root,
      this.opts('SAVE', true),
    );
  }

  lock(): Observable<OpeningBalanceState> {
    return this.http.post<OpeningBalanceState, Record<string, never>>(
      null,
      {},
      apiDtnn.openingBalance.lock,
      this.opts('LOCK', true),
    );
  }

  template(): Observable<Blob> {
    return this.httpClient.get(apiDtnn.openingBalance.template, { ...this.opts('TEMPLATE'), responseType: 'blob' });
  }

  /** Multipart đi thẳng `HttpClient` (AppHttpApiService đặt sẵn Content-Type JSON ⇒ mất boundary). */
  importFile(file: File): Observable<OpeningBalanceLine[]> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.httpClient
      .post<{ data?: OpeningBalanceLine[] }>(apiDtnn.openingBalance.import, formData, this.opts('IMPORT', true))
      .pipe(map((res) => res?.data ?? []));
  }
}
