import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { api } from '@core/api.const';
import { AppHttpApiService } from '@core/http-api.service';
import { environment } from '@environment';
import { HttpApiService } from '@cdtnn-core/common';
import type { Observable } from 'rxjs';

/**
 * Gọi bộ endpoint SSO do `category-service` phục vụ (SsoController của module `common`).
 *
 * File RIÊNG của project DTNN — cố ý KHÔNG dùng `src/app/features/auth/` của đối tác, vì thư mục
 * đó bị ghi đè mỗi lần copy base mới. Đường dẫn vẫn lấy từ `@core/api.const` (file VENDORED) nên
 * đối tác đổi context path thì bên này tự theo.
 */
export const AUTH_REQUEST_ID = {
  LOGIN: 'login',
  LOGOUT: 'logout',
  GET_TOKEN_CALLBACK: 'get-token-callback',
} as const;

/** Đúng hình dạng Keycloak trả về — BE giữ nguyên snake_case, xem SsoTokenRes. */
export interface SsoTokenResponse {
  access_token: string;
  expires_in: number;
  refresh_token: string;
  refresh_expires_in: number;
  token_type?: string;
  id_token?: string;
  session_state?: string;
  scope?: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(AppHttpApiService);

  /**
   * Lấy URL để điều hướng cả trang sang Keycloak.
   *
   * `redirectUri` PHẢI nằm trong `sso.allowed-redirect-uris` của BE và trùng tuyệt đối với
   * "Valid redirect URIs" của client trên Keycloak — lệch một cổng là Keycloak từ chối.
   */
  login(redirectUri = `${window.location.origin}${environment.callbackUrl}`): Observable<{ redirectUrl: string }> {
    return this.http.get(null, api.login, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.LOGIN),
      redirectUri,
    });
  }

  /** Đổi `code` + `state` nhận từ Keycloak lấy token. `state` chỉ dùng được MỘT lần. */
  getTokenCallbackWithCode(code: string, state: string): Observable<SsoTokenResponse> {
    return this.http.get(null, api.loginWithCode, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.GET_TOKEN_CALLBACK),
      code,
      state,
    });
  }

  /** Kết thúc phiên SSO phía Keycloak. BE đọc danh tính từ header Authorization. */
  logout(): Observable<unknown> {
    return this.http.get(null, api.logout, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.LOGOUT),
    });
  }
}
