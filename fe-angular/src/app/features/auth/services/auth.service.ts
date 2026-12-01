import { HttpContext } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { api } from '@core/api.const';
import { AppHttpApiService } from '@core/http-api.service';
import { environment } from '@environment';
import { HttpApiService } from '@cdtnn-core/common';
import { catchError, Observable, of, retry, throwError } from 'rxjs';

export const AUTH_REQUEST_ID = {
  LOGIN: 'login',
  LOGOUT: 'logout',
  CHANGE_PASSWORD: 'changePassword',
  GET_TOKEN_CALLBACK: 'get-token-callback',
} as const;
@Injectable({
  providedIn: 'root',
})
export class AuthService {
  // Implement authentication logic here
  private readonly http = inject(AppHttpApiService);

  login(
    redirectUri = `${window.location.origin}${environment.callbackUrl}`,
    options?: Record<string, unknown>,
  ): Observable<{ redirectUrl: string }> {
    return this.http.get(null, api.login, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.LOGIN),
      ...options,
      redirectUri,
    });
  }
  logout(): Observable<unknown> {
    return this.http
      .get(null, api.logout, {
        context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.LOGOUT),
      })
      .pipe(
        retry({
          count: 3,
          delay: (_: any, retryCount: number) => {
            console.log('___LOGOUT_RETRYING___ ', retryCount);
            return of(1000);
          },
          resetOnSuccess: true,
        }),
        catchError((err) => {
          console.error('Logout failed after 3 retries:', err);
          return throwError(() => err);
        }),
      );
  }
  changePassword(body: unknown): Observable<unknown> {
    return this.http.post(null, body, api.changePassword, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.CHANGE_PASSWORD),
    });
  }

  getTokenCallbackWithCode(code: string, state: string): Observable<{ accessToken: string; refreshToken: string }> {
    return this.http.get(null, `${api.loginWithCode}`, {
      context: new HttpContext().set(HttpApiService.REQUEST_ID, AUTH_REQUEST_ID.GET_TOKEN_CALLBACK),
      code,
      state,
    });
  }
}
