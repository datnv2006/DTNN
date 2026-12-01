// [VENDORED tu base code doi tac] src/app/core/services/token.service.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/services/token.service.ts
import { HttpBackend, HttpClient } from '@angular/common/http';
import { inject, Injectable } from '@angular/core';
import { environment } from '@environment';
import { BehaviorSubject, map, type Observable, throwError } from 'rxjs';
import { Router } from '@angular/router';
import { api } from '@core/api.const';
import { TokenConstants } from '@core/constants/token.const';
import { CookieOptions, CookieStorage } from '@core/storage/impl/cookie-impl';
import { ROUTE_PATHS } from '@core/constants/router.const';
import { CheckDomainisValid } from '@utils/check-domain-isValid';

@Injectable({
  providedIn: 'root',
})
export class TokenService {
  private static readonly ACCESS_TOKEN = TokenConstants.ACCESS_TOKEN;
  private static readonly REFRESH_TOKEN = TokenConstants.REFRESH_TOKEN;
  private static readonly ACCESS_TOKEN_EXPIRE = TokenConstants.ACCESS_TOKEN_EXPIRE;
  private static readonly REFRESH_TOKEN_EXPIRE = TokenConstants.REFRESH_TOKEN_EXPIRE;

  private readonly cookieStorage = inject(CookieStorage);
  private accessToken: string | null = null;
  private refreshToken: string | null = null;
  public readonly logout$ = new BehaviorSubject(false);
  private readonly router = inject(Router);
  private readonly httpBackend = inject(HttpBackend);

  setToken(accessToken: string, expireAccess: number, refreshToken: string, expireRefresh: number): void {
    this.accessToken = accessToken;
    this.refreshToken = refreshToken;
    const now = Date.now();
    const accessTokenExpire = new Date(now + expireAccess * 1000);
    const refreshTokenExpire = new Date(now + expireRefresh * 1000);
    const hostname = window.location.hostname;
    const isDomainValid = CheckDomainisValid(hostname);
    const domain = isDomainValid ? `.${hostname}` : hostname;

    const configPath: CookieOptions = {
      path: '/',
      secure: isDomainValid,
      domain: domain,
      sameSite: 'Lax',
    };

    this.cookieStorage.set(TokenService.ACCESS_TOKEN, accessToken, configPath);
    this.cookieStorage.set(TokenService.REFRESH_TOKEN, refreshToken, configPath);
    this.cookieStorage.set(TokenService.ACCESS_TOKEN_EXPIRE, accessTokenExpire.toUTCString(), configPath);
    this.cookieStorage.set(TokenService.REFRESH_TOKEN_EXPIRE, refreshTokenExpire.toUTCString(), configPath);
  }

  preFetchTokens(): string | null {
    this.accessToken = this.cookieStorage.get(TokenService.ACCESS_TOKEN) as string;
    this.refreshToken = this.cookieStorage.get(TokenService.REFRESH_TOKEN) as string;
    return this.refreshToken;
  }

  handleRefreshToken(): Observable<IRefreshTokenResponse> {
    const refreshToken = this.preFetchTokens();
    if (!refreshToken) {
      this.logout();
      return throwError(() => ({
        message: 'Refresh_Token is null, please login again.',
      }));
    }
    return new HttpClient(this.httpBackend)
      .post<IRefreshTokenResponse>(environment.apiUrl + api.refreshToken, {
        refreshToken: refreshToken,
      })
      .pipe(map((res: any) => res.data));
  }

  getAccessToken(): string | null {
    if (!this.accessToken) {
      return this.cookieStorage.get(TokenService.ACCESS_TOKEN) as string;
    }
    return this.accessToken;
  }

  getRefreshToken(): string | null {
    if (!this.refreshToken) {
      const refreshTokenExpire = this.cookieStorage.get(TokenService.REFRESH_TOKEN_EXPIRE);

      const currentTime = Date.now();
      const refreshTokenExpireTime = refreshTokenExpire ? new Date(refreshTokenExpire as string).getTime() : 0;
      if (refreshTokenExpire && currentTime < refreshTokenExpireTime) {
        this.refreshToken = this.cookieStorage.get(TokenService.REFRESH_TOKEN) as string;
      } else {
        this.removeToken();
      }
    }
    return this.refreshToken;
  }

  logout(): void {
    this.logout$.next(true);
    setTimeout(() => {
      this.logout$.next(false);
    }, 100);
    this.removeToken();
    this.router.navigate([ROUTE_PATHS.AUTH]);
  }

  removeToken(): void {
    this.cookieStorage.remove(TokenService.ACCESS_TOKEN, { path: '/', domain: `.${window.location.hostname}` });
    this.cookieStorage.remove(TokenService.REFRESH_TOKEN, { path: '/', domain: `.${window.location.hostname}` });
    this.cookieStorage.remove(TokenService.ACCESS_TOKEN_EXPIRE, { path: '/', domain: `.${window.location.hostname}` });
    this.cookieStorage.remove(TokenService.REFRESH_TOKEN_EXPIRE, { path: '/', domain: `.${window.location.hostname}` });
    this.accessToken = null;
    this.refreshToken = null;
  }
}

export interface IRefreshTokenResponse {
  access_token: string;
  expires_in: number;
  refresh_expires_in: number;
  refresh_token: string;
  token_type: string;
  id_token: string;
  not_before_policy: number;
  session_state: string;
  scope: string;
  user_type: string;
  url_viags: string;
  is_duplicate: true;
}
