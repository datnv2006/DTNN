// [VENDORED tu base code doi tac] src/app/core/storage/impl/cookie-impl.ts @ commit 2bf9f1e, copy 2026-08-21
// KHONG sua tay o day. Doi tac sua ban goc -> so bang:
//   git diff 2bf9f1e -- src/app/core/storage/impl/cookie-impl.ts
import { inject, Injectable, PLATFORM_ID } from '@angular/core';
import type { StoreBase } from '../store.base';
import { isPlatformBrowser } from '@angular/common';
export type CookieOptions = {
  expires?: number;
  path?: string;
  secure?: boolean;
  domain?: string;
  sameSite?: 'Lax' | 'Strict' | 'None';
};
@Injectable({
  providedIn: 'root',
})
export class CookieStorage implements StoreBase<Document['cookie']> {
  private readonly platform = inject(PLATFORM_ID);

  storeType!: Document['cookie'];
  setup(): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    this.storeType = document.cookie;
  }
  hasKey(key: string): boolean {
    return document.cookie.split(';').some((item) => item.trim().startsWith(`${key}=`));
  }
  get(key: string): unknown {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    try {
      const match = new RegExp(`(^| )${key}=([^;]+)`).exec(document.cookie);
      if (match) {
        const value = decodeURIComponent(match[2]);
        // Nếu là JSON thì parse, không thì trả về string
        try {
          return JSON.parse(value);
        } catch {
          return value;
        }
      }
    } catch {
      return null;
    }
    return null;
  }
  remove(
    key: string,
    options?: Partial<CookieOptions>,
  ): void {
    const resolved: Partial<CookieOptions> = options ?? {
      path: '/',
      domain: window.location.hostname,
    };
    document.cookie = `${key}=; expires=Thu, 01 Jan 1970 00:00:00 UTC; path=${resolved.path}; domain=${resolved.domain};`;
  }
  set(key: string, value: unknown, config?: CookieOptions): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    if (!key) {
      return;
    }
    let cookieString = `${key}=${encodeURIComponent(JSON.stringify(value))}; path=${config?.path || '/'};`;
    if (config?.expires) {
      const date = new Date();
      date.setTime(date.getTime() + config.expires * 1000);
      cookieString += ` expires=${date.toUTCString()};`;
    }
    if (config?.secure) {
      cookieString += ' secure;';
    }
    if (config?.domain) {
      cookieString += ` domain=${config.domain};`;
    }
    document.cookie = cookieString;
  }
  clearAll(): void {
    if (!isPlatformBrowser(this.platform)) {
      return;
    }
    document.cookie.split(';').forEach((c) => {
      const key = c.split('=')[0].trim();
      this.remove(key);
    });
  }
  // Implementation details would go here
}
