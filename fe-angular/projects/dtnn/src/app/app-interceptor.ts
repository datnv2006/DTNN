// [VENDORED tu base code doi tac] src/app/app-interceptor.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/app-interceptor.ts
// [PATCH DTNN 2026-10-26] handleRefreshToken: 401 từ API ký số SIM SAU refresh không logout (ĐT Ký số SIM §4, §12 #7).
//   Gỡ patch = xoá `SIM_SIGN_URL` + nhánh `refreshed && SIM_SIGN_URL` trong catchError của handleRefreshToken.
import { HttpErrorResponse, HttpEvent, HttpHandlerFn, HttpRequest } from '@angular/common/http';
import { ExceptionHandler } from './exception-handler';
import { catchError, filter, finalize, map, Subject, switchMap, take, throwError, type Observable } from 'rxjs';
import { inject } from '@angular/core';
import { HttpApiService } from '@cdtnn-core/common';
import { environment } from '@environment';
import { CookieStorage } from '@core/storage/impl/cookie-impl';
import { TokenConstants } from '@core/constants/token.const';
import { TokenService } from '@core/services/token.service';
import { TranslateService } from '@ngx-translate/core';
import { LoadingService } from '@cdtnn-core/ui';
import { UiService } from '@core/services/ui.service';

/** URL proxy API ký số SIM (`/sim-sign/proxy/**`). API của luồng (`…/sim-sign/document|save`) KHÔNG vá: 401 ở đó vẫn logout. */
const SIM_SIGN_URL = /\/sim-sign\/proxy\//;

let currentLoading: LoadingService | null = null;
let isRefreshing = false;
let requestCount = 0;

const tokenSubject: Subject<string> = new Subject<string>();
export function AppInterceptor(req: HttpRequest<unknown>, next: HttpHandlerFn): Observable<HttpEvent<unknown>> {
  const { loadingService, cookieService, uiService } = withDependencyInjection();
  const tokenService = inject(TokenService);
  const translateService = inject(TranslateService);
  console.log('___AppInterceptor called___');

  // Get or generate request ID
  const requestId = req.context.get(HttpApiService.REQUEST_ID) || `req-${Date.now()}-${crypto.getRandomValues(new Uint32Array(1))[0].toString(36)}`;
  console.log('Request ID:', requestId);

  withLoadingIndicator(req, loadingService, requestId);
  withLogging(req);
  const outerReq = withCustomRequestHeaders(req, cookieService);
  // Add any custom logic here
  return next(outerReq).pipe(
    catchError((error: HttpErrorResponse | Error) => {
      if (error instanceof HttpErrorResponse && error.status === 401 && !req.url.includes('login')) {
        return handleRefreshToken(error, req, next, tokenService, loadingService, translateService);
      }
      return ExceptionHandler.handleError(error, uiService);
    }),
    finalize(() => {
      console.log('Finalize - clearing loading for:', requestId);
      loadingService.setLoading({
        isLoading: false,
        id: requestId,
      });
    }),
  );
}
// add more dependency injection
function withDependencyInjection(): {
  loadingService: LoadingService;
  cookieService: CookieStorage;
  uiService: UiService;
} {
  // Implement dependency injection logic if needed
  if (!currentLoading) {
    // singleton pattern
    currentLoading = inject(LoadingService);
  }

  const cookieService = inject(CookieStorage);
  const uiService = inject(UiService);
  return {
    loadingService: currentLoading,
    cookieService,
    uiService,
  };
}

//  modifying request headers
function withCustomRequestHeaders(req: HttpRequest<unknown>, cookieService: CookieStorage): HttpRequest<unknown> {
  // Modify the request as needed, e.g., add headers
  const authToken = inject(TokenService);
  let modifiedReq = req.clone();
  if (authToken.getAccessToken()) {
    modifiedReq = req.clone({
      headers: req.headers.append(TokenConstants.AUTHORIZATION, `Bearer ${authToken.getAccessToken()}`),
    });
  }

  return modifiedReq;
}

function withLoadingIndicator<T>(req: HttpRequest<T>, loadingService: LoadingService, requestId: string): void {
  // Implement loading indicator logic here
  // ignore if the request is for specific urls
  console.log(`Loading started for request to ${req.url}, requestID: ${requestId}`);
  loadingService.setLoading({
    isLoading: true,
    id: requestId,
  });
  // disable loading indicator when request completes
}

function withLogging<T>(req: HttpRequest<T>): void {
  if (!environment.production) {
    console.debug(`==============Request made to ${req.url} with method ${req.method}==============`);
  }
}

function handleRefreshToken(
  err: HttpErrorResponse,
  req: HttpRequest<unknown>,
  next: HttpHandlerFn,
  tokenService: TokenService,
  loadingService: LoadingService,
  translateService: TranslateService,
): Observable<HttpEvent<unknown>> {
  if (isRefreshing) {
    return tokenSubject.pipe(
      filter((token) => token != null),
      take(1),
      switchMap((jwt) => {
        return next(addAuthorization(req, jwt, translateService));
      }),
    );
  }
  isRefreshing = true;
  let refreshed = false;
  return tokenService.handleRefreshToken().pipe(
    take(1),
    map((res) => {
      tokenService.setToken(res.access_token, res.expires_in, res.refresh_token, res.refresh_expires_in);
      refreshed = true;
      isRefreshing = false;
      tokenSubject.next(res.access_token);
      return res;
    }),
    switchMap((res) => next(addAuthorization(req, res.access_token, translateService))),
    catchError((error: unknown) => {
      // Token vừa làm mới mà API ký số vẫn từ chối = lỗi cấu hình phía ký số, KHÔNG phải phiên hết hạn:
      // báo lỗi cho màn ký, không đăng xuất. (Refresh thất bại thì `refreshed` còn false ⇒ logout như cũ.)
      if (refreshed && SIM_SIGN_URL.test(req.url)) {
        return throwError(() => error);
      }
      loadingService.setLoading({
        isLoading: false,
        id: req.context.get(HttpApiService.REQUEST_ID),
      });
      tokenService.logout();
      requestCount = 0;

      return throwError(() => 'EXPIRED');
    }),
  );
}

function addAuthorization(
  httpRequest: HttpRequest<unknown>,
  token: string,
  translateService: TranslateService,
): HttpRequest<unknown> {
  return httpRequest.clone({
    setHeaders: {
      Authorization: `Bearer ${token}`,
      'Accept-Language': translateService.currentLang || 'vi',
      // 'X-Frame-Options':'SAMEORIGIN'
    },
  });
}
