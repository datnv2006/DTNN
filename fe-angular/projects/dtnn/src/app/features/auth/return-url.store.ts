/**
 * Ghi nhớ trang người dùng định vào, để sau khi đăng nhập quay lại đúng chỗ.
 *
 * Phải giữ ở `sessionStorage` chứ không gửi kèm query: `redirect_uri` gửi Keycloak là một giá trị
 * CỐ ĐỊNH nằm trong allowlist của BE và whitelist của client — nhét thêm tham số vào đó là
 * Keycloak từ chối. Giá trị chỉ sống trong tab hiện tại và bị xoá ngay khi dùng.
 */
const KEY = 'dtnn.sso.returnUrl';

/** Chỉ nhận đường dẫn nội bộ. Chặn `//evil.tld` và URL tuyệt đối — tránh open redirect. */
function isSafe(url: string | null | undefined): url is string {
  return !!url && url.startsWith('/') && !url.startsWith('//');
}

export function saveReturnUrl(url: string | null | undefined): void {
  try {
    if (isSafe(url)) {
      sessionStorage.setItem(KEY, url);
    }
  } catch {
    // Chế độ ẩn danh / trình duyệt chặn storage: bỏ qua, chỉ mất tính năng quay lại đúng trang.
  }
}

export function takeReturnUrl(): string {
  try {
    const url = sessionStorage.getItem(KEY);
    sessionStorage.removeItem(KEY);
    return isSafe(url) ? url : '/';
  } catch {
    return '/';
  }
}
