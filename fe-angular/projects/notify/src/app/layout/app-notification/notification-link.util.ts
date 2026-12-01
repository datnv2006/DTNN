import type { Route, Router } from '@angular/router';

/** Link hợp lệ: đường dẫn tương đối, cùng domain. Kiểm lại dù backend đã lọc. */
export function isSafeRelativeLink(link: string | null | undefined): link is string {
  if (!link?.startsWith('/')) {
    return false;
  }
  if (link.startsWith('//') || link.includes('\\') || hasControlOrSpace(link)) {
    return false;
  }
  return isSameOrigin(link);
}

/**
 * Đích mở khi bấm thông báo, hoặc `null` nếu không mở được. Từ 13/10 backend ghép `BASE_URL` của app WEB
 * phục vụ phân hệ (bảng NTF_CLIENT_APP) ⇒ link có thể là URL tuyệt đối `http(s)://`:
 * - cùng origin ⇒ đổi về đường dẫn tương đối (để còn đi router trong SPA);
 * - khác origin ⇒ giữ nguyên URL (app web khác domain/cổng) — chỉ nhận http/https, không userinfo.
 */
export function resolveNotificationLink(link: string | null | undefined): string | null {
  if (!link || hasControlOrSpace(link) || link.includes('\\')) {
    return null;
  }
  if (link.startsWith('/')) {
    return isSafeRelativeLink(link) ? link : null;
  }
  let url: URL;
  try {
    url = new URL(link);
  } catch {
    return null;
  }
  if ((url.protocol !== 'http:' && url.protocol !== 'https:') || url.username || url.password) {
    return null;
  }
  if (typeof location !== 'undefined' && url.origin === location.origin) {
    return url.pathname + url.search + url.hash;
  }
  return url.href;
}

/** Trình duyệt bỏ TAB/LF khi phân giải URL (`/\t/evil.com` thành `//evil.com`) nên cấm mọi ký tự điều khiển + khoảng trắng. */
function hasControlOrSpace(link: string): boolean {
  for (const char of link) {
    const code = char.codePointAt(0) ?? 0;
    if (code <= 0x20 || (code >= 0x7f && code <= 0x9f)) {
      return true;
    }
  }
  return false;
}

/** Lớp bảo vệ thứ hai: phân giải thật rồi so origin. Không có `location` (môi trường test) thì bỏ qua. */
function isSameOrigin(link: string): boolean {
  if (typeof location === 'undefined') {
    return true;
  }
  try {
    return new URL(link, location.origin).origin === location.origin;
  } catch {
    return false;
  }
}

/** Gom `path` cấp 1 của app; route path '' (layout) thì đi tiếp vào children. */
function collectTopPaths(routes: readonly Route[], into = new Set<string>()): Set<string> {
  for (const route of routes) {
    const path = route.path ?? '';
    if (path === '') {
      if (route.children) {
        collectTopPaths(route.children, into);
      }
    } else if (path !== '**') {
      into.add(path.split('/')[0]);
    }
  }
  return into;
}

/**
 * Đoạn đầu của link khớp route cấp 1 của app này ⇒ điều hướng trong SPA; khác ⇒ app khác cùng domain
 * (khác public path). Không dựa vào base href vì mọi app đều build `/`.
 */
export function isOwnRoute(link: string, router: Router): boolean {
  const first = link.split(/[/?#]/)[1] ?? '';
  return first !== '' && collectTopPaths(router.config).has(first);
}
