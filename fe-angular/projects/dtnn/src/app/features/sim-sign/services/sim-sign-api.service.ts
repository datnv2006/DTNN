import { HttpClient, HttpContext, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { apiDtnn } from '@core/api.dtnn.const';
import { SKIP_GLOBAL_LOADING } from '@core/global-loading.interceptor';
import { SKIP_ERROR_TOAST } from '@core/silent-error.interceptor';
import { map, type Observable, shareReplay, tap } from 'rxjs';
import type {
  SignatureTemplate,
  SignatureTemplateInput,
  SignerProfile,
  SimCreateRequest,
  SimPage,
  SimSignConfig,
  SimSignDocument,
  SimSignTarget,
  SimTransaction,
} from '../dto/sim-sign.dto';

/** Gốc proxy ký số ở config-engine — chuyển tiếp nguyên văn tới API ký số (ĐT §5 "Cách 2"). */
export const SIM_SIGN_ROOT = apiDtnn.simSign.proxy;
const CONFIG_URL = apiDtnn.simSign.config;
const CONFIG_TTL_MS = 5 * 60 * 1000;

/** Bóc envelope chuẩn `{data}` nếu có; API proxy trả thẳng thì giữ nguyên. */
const unwrap = <T>(res: unknown, marker: string): T => {
  const body = res as Record<string, unknown> | null;
  if (body && !(marker in body) && body['data'] && typeof body['data'] === 'object') {
    return body['data'] as T;
  }
  return res as T;
};

/**
 * Mọi lời gọi ký số: lỗi hiện tại chỗ (SKIP_ERROR_TOAST) nên toast toàn cục không bật; polling và cấu hình chạy ngầm
 * (SKIP_GLOBAL_LOADING). Token do `AppInterceptor` gắn. Không ghi log, không lưu PIN / PDF / ảnh mẫu.
 */
@Injectable({ providedIn: 'root' })
export class SimSignApiService {
  private readonly http = inject(HttpClient);
  private cache: { at: number; value$: Observable<SimSignConfig> } | null = null;

  private ctx(background = false): HttpContext {
    const context = new HttpContext().set(SKIP_ERROR_TOAST, true);
    return background ? context.set(SKIP_GLOBAL_LOADING, true) : context;
  }

  /** Lỗi lấy cấu hình được báo lên (KHÔNG coi là `enabled=false` — người gọi quyết định). Chỉ nhớ lần thành công (5 phút). */
  config(): Observable<SimSignConfig> {
    if (!this.cache || Date.now() - this.cache.at >= CONFIG_TTL_MS) {
      this.cache = {
        at: Date.now(),
        value$: this.http.get<unknown>(CONFIG_URL, { context: this.ctx(true) }).pipe(
          map((res) => unwrap<SimSignConfig>(res, 'enabled')),
          map((cfg) => ({ ...cfg, enabled: cfg?.enabled === true, pinOnWeb: cfg?.pinOnWeb === true })),
          tap({
            error: () => {
              this.cache = null;
            },
          }),
          shareReplay(1),
        ),
      };
    }
    return this.cache.value$;
  }

  profile(): Observable<SignerProfile> {
    return this.http.get<SignerProfile>(`${SIM_SIGN_ROOT}/signer-profile/me`, { context: this.ctx() });
  }

  /** Hỏi Ban Cơ yếu chứng thư của SIM — server chờ tối đa 30 giây. */
  checkCertificate(): Observable<SignerProfile> {
    return this.http.post<SignerProfile>(`${SIM_SIGN_ROOT}/signer-profile/me/sim-certificate`, null, {
      context: this.ctx(),
    });
  }

  templates(page: number, size: number): Observable<SimPage<SignatureTemplate>> {
    return this.http.get<SimPage<SignatureTemplate>>(`${SIM_SIGN_ROOT}/signature-templates`, {
      params: { page, size },
      context: this.ctx(true),
    });
  }

  templateImage(id: string): Observable<Blob> {
    return this.http.get(`${SIM_SIGN_ROOT}/signature-templates/${id}/image`, {
      responseType: 'blob',
      context: this.ctx(true),
    });
  }

  saveTemplate(input: SignatureTemplateInput, image: File | null, id?: string): Observable<SignatureTemplate> {
    const form = new FormData();
    form.append('data', new Blob([JSON.stringify(input)], { type: 'application/json' }));
    if (image) {
      form.append('image', image, image.name);
    }
    const url = `${SIM_SIGN_ROOT}/signature-templates`;
    return id
      ? this.http.put<SignatureTemplate>(`${url}/${id}`, form, { context: this.ctx() })
      : this.http.post<SignatureTemplate>(url, form, { context: this.ctx() });
  }

  setDefaultTemplate(id: string): Observable<SignatureTemplate> {
    return this.http.post<SignatureTemplate>(`${SIM_SIGN_ROOT}/signature-templates/${id}/default`, null, {
      context: this.ctx(),
    });
  }

  deleteTemplate(id: string): Observable<void> {
    return this.http.delete<void>(`${SIM_SIGN_ROOT}/signature-templates/${id}`, { context: this.ctx() });
  }

  /**
   * Tạo giao dịch qua BE của luồng (`POST <baseUrl>/{id}/sim-sign/transactions`): BE tự đọc PDF hệ thống, trình duyệt
   * KHÔNG tải tệp lên. `idempotencyKey` mới cho MỖI lần người dùng bấm ký (gửi lại cùng khoá khi mạng chập chờn).
   * `pin` (chỉ khi `pinOnWeb`) đi bằng header `X-Sim-Pin` duy nhất ở lời gọi này — không vào body, URL, log hay trạng thái.
   */
  createTransaction(
    target: SimSignTarget,
    request: SimCreateRequest,
    idempotencyKey: string,
    pin?: string,
  ): Observable<SimTransaction> {
    let headers = new HttpHeaders({ 'Idempotency-Key': idempotencyKey });
    if (pin) {
      headers = headers.set('X-Sim-Pin', pin);
    }
    return this.http.post<SimTransaction>(`${target.baseUrl}/${target.id}/sim-sign/transactions`, request, {
      headers,
      context: this.ctx(),
    });
  }

  transaction(id: string): Observable<SimTransaction> {
    return this.http.get<SimTransaction>(`${SIM_SIGN_ROOT}/transactions/${id}`, { context: this.ctx(true) });
  }

  cancel(id: string): Observable<SimTransaction> {
    return this.http.post<SimTransaction>(`${SIM_SIGN_ROOT}/transactions/${id}/cancel`, null, {
      context: this.ctx(true),
    });
  }

  /** Giao dịch của tôi theo văn bản (ĐT §7.9) — tìm giao dịch đang chờ khi tạo mới bị 409. */
  findTransactions(sourceSystem: string, sourceRef: string): Observable<SimTransaction[]> {
    return this.http
      .get<SimPage<SimTransaction>>(`${SIM_SIGN_ROOT}/transactions`, {
        params: { sourceSystem, sourceRef, page: 0, size: 20 },
        context: this.ctx(true),
      })
      .pipe(map((page) => page?.content ?? []));
  }

  /** ĐT §8.1 — PDF cần ký + vị trí khung đề xuất + khoá văn bản (sourceSystem/sourceRef do BE cấp, không do người dùng nhập). */
  document(target: SimSignTarget): Observable<SimSignDocument> {
    return this.http
      .get<unknown>(`${target.baseUrl}/${target.id}/sim-sign/document`, { context: this.ctx() })
      .pipe(map((res) => unwrap<SimSignDocument>(res, 'pdfBase64')));
  }

  /** ĐT §8.2 — BE tự lấy bản đã ký từ API ký số theo `maGiaoDich`; idempotent nên gọi lại được. */
  save(target: SimSignTarget, maGiaoDich: string): Observable<unknown> {
    return this.http.post<unknown>(
      `${target.baseUrl}/${target.id}/sim-sign/save`,
      { maGiaoDich },
      { context: this.ctx() },
    );
  }
}
