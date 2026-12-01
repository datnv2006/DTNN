import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { LoadingService } from '@cdtnn-core/ui';
import { CookieStorage } from '@core/storage/impl/cookie-impl';
import { type IRefreshTokenResponse, TokenService } from '@core/services/token.service';
import { UiService } from '@core/services/ui.service';
import { TranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';
import { AppInterceptor } from './app-interceptor';

/**
 * Vá hẹp ở `AppInterceptor` [VENDORED]: sau khi đã làm mới token mà API ký số SIM vẫn trả lỗi (401) thì KHÔNG đăng xuất
 * (ĐT §4, §12 #7). Mọi URL khác giữ nguyên hành vi cũ: lượt bắn lại lỗi ⇒ logout.
 */
describe('AppInterceptor — API ký số SIM không làm đăng xuất', () => {
  const SIM_URL = '/config-engine/api/sim-sign/proxy/signer-profile/me';
  const OTHER_URL = '/category/api/ap-domain/search';
  let http: HttpClient;
  let backend: HttpTestingController;
  let token: jasmine.SpyObj<TokenService>;

  beforeEach(() => {
    token = jasmine.createSpyObj<TokenService>('TokenService', ['getAccessToken', 'handleRefreshToken', 'setToken', 'logout']);
    token.getAccessToken.and.returnValue('old');
    token.handleRefreshToken.and.returnValue(
      of({ access_token: 'new', expires_in: 300, refresh_token: 'r2', refresh_expires_in: 1800 } as unknown as IRefreshTokenResponse),
    );
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([AppInterceptor])),
        provideHttpClientTesting(),
        { provide: TokenService, useValue: token },
        { provide: LoadingService, useValue: { setLoading: () => undefined } },
        { provide: CookieStorage, useValue: {} },
        { provide: UiService, useValue: { notice: () => undefined } },
        { provide: TranslateService, useValue: { currentLang: 'vi' } },
      ],
    });
    http = TestBed.inject(HttpClient);
    backend = TestBed.inject(HttpTestingController);
  });

  afterEach(() => backend.verify());

  /** Lượt 1 401 → refresh → lượt 2 (bắn lại) trả `status`. */
  function failTwice(url: string, retryStatus: number): { status?: number; error?: unknown } {
    const result: { status?: number; error?: unknown } = {};
    http.get(url).subscribe({
      error: (e) => {
        result.error = e;
        result.status = e?.status;
      },
    });
    backend.expectOne(url).flush('', { status: 401, statusText: 'Unauthorized' });
    expect(token.handleRefreshToken).toHaveBeenCalledTimes(1);
    const retry = backend.expectOne(url);
    expect(retry.request.headers.get('Authorization')).toBe('Bearer new');
    retry.flush('', { status: retryStatus, statusText: 'x' });
    return result;
  }

  it('API ký số: 401 sau refresh ⇒ báo lỗi cho màn ký, KHÔNG logout', () => {
    const r = failTwice(SIM_URL, 401);
    expect(r.status).toBe(401);
    expect(token.logout).not.toHaveBeenCalled();
  });

  it('API ký số: 502 ở lượt bắn lại ⇒ KHÔNG logout', () => {
    const r = failTwice(SIM_URL, 502);
    expect(r.status).toBe(502);
    expect(token.logout).not.toHaveBeenCalled();
  });

  it('API của luồng (…/{id}/sim-sign/document|save) KHÔNG được vá: lượt bắn lại 401 vẫn logout', () => {
    failTwice('/report/api/report-instance/3/sim-sign/save', 401);
    expect(token.logout).toHaveBeenCalledTimes(1);
  });

  it('URL khác: lượt bắn lại 401 vẫn logout như cũ', () => {
    const r = failTwice(OTHER_URL, 401);
    expect(r.error).toBe('EXPIRED');
    expect(token.logout).toHaveBeenCalledTimes(1);
  });

  // Không có ca "refresh thất bại ⇒ vẫn logout": nhánh đó của `AppInterceptor` gốc để `isRefreshing=true` vĩnh viễn
  // (biến module, không reset được) nên chạy nó sẽ làm mọi spec sau — thứ tự ngẫu nhiên — kẹt ở nhánh chờ token.
  // Điều kiện `refreshed` (false khi refresh lỗi) được kiểm gián tiếp ở ca "URL khác" bên trên.

  it('token hết hạn thật: refresh rồi bắn lại thành công ⇒ màn ký nhận dữ liệu', () => {
    let body: unknown;
    http.get(SIM_URL).subscribe((b) => (body = b));
    backend.expectOne(SIM_URL).flush('', { status: 401, statusText: 'Unauthorized' });
    backend.expectOne(SIM_URL).flush({ hasPhone: true });
    expect(body).toEqual({ hasPhone: true });
    expect(token.logout).not.toHaveBeenCalled();
  });
});
